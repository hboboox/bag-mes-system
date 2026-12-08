"""Run against the dedicated experiment-3 service after importing schema and seed data."""
import concurrent.futures
import datetime as dt
import json
from pathlib import Path
import statistics
import time
from urllib.request import Request, urlopen
from urllib.error import HTTPError
import uuid

BASE = 'http://127.0.0.1:18080'
OUT = Path(__file__).resolve().parent
RUN = uuid.uuid4().hex[:8]
events = []

def call(label, method, path, expected, payload=None, headers=None):
    body = None if payload is None else json.dumps(payload).encode()
    request = Request(BASE + path, data=body, method=method,
                      headers={'Content-Type': 'application/json', **(headers or {})})
    start = time.perf_counter_ns()
    try:
        response = urlopen(request, timeout=15)
    except HTTPError as error:
        response = error
    with response:
        status, data = response.status, json.load(response)
    events.append(dict(label=label, method=method, path=path, request=payload,
                       status=status, elapsedMs=(time.perf_counter_ns()-start)/1e6, response=data))
    assert status in (expected if isinstance(expected, tuple) else (expected,)), (label,status,data)
    assert data['traceId']
    return data['data']

def make_order(name, product, priority, due, route):
    order = call(name,'POST','/api/work-orders',201,dict(orderNo=f'E3-{RUN}-{name}',
        productName=product,quantity=30,priority=priority,dueDate=f'2026-12-01T{due}:00',
        materialReady=True,status='RELEASED'))
    prev = None
    for seq, (code, minutes) in enumerate(route,1):
        op = call(f'{name}-{seq}','POST','/api/operations',201,dict(workOrderId=order['id'],
            operationCode=code,operationName=code,sequenceNo=seq,standardProcessingTime=minutes,
            predecessorOperationId=prev,requiredSkillCode=code))
        prev = op['id']
    return order

def submit(label, ids, start='08:00', end='17:00', expected=201):
    return call(label,'POST','/api/scheduling-tasks',expected,dict(workOrderIds=ids,
       planStartTime=f'2026-12-01T{start}:00',planEndTime=f'2026-12-01T{end}:00',
       strategyType='HYBRID_EDD_SPT',strategyParams=dict(priorityFirst=True,dueDateToleranceMinutes=0,
       setupPenaltyMinutes=15,balanceLoad=True,minimizeIdle=True),remark='Experiment 3 integration'),
       {'Idempotency-Key':uuid.uuid4().hex})

def stamp(value):
    return dt.datetime.fromisoformat(value)

def minutes(a,b):
    return (b-a).total_seconds()/60

def assert_and_measure(input, run):
    details=run['details']
    orders={r['id']:r for r in input['orders']}
    ops={r['id']:r for r in input['operations']}
    by_op={row['operationId']:row for row in details}
    assert len(by_op)==len(ops)==len(details)
    rows=[r for r in details if r['schedulingStatus']=='SCHEDULED']
    assert all(r['conflictReason'] and r['startTime'] is None and r['equipmentId'] is None
               for r in details if r['schedulingStatus']!='SCHEDULED')
    total_minutes=0
    for r in rows:
        first,last=stamp(r['startTime']),stamp(r['endTime'])
        op,order=ops[r['operationId']],orders[r['workOrderId']]
        assert first<last<=stamp(order['dueDate']) and r['allocationReason']
        assert order['status']=='RELEASED' and order['materialReady']
        assert any(w['equipmentId']==r['equipmentId'] and w['workerId']==r['workerId']
                   and w['operationCode']==op['operationCode'] and w['skillCode']==op['requiredSkillCode']
                   and stamp(w['starts'])<=first<last<=stamp(w['ends'])
                   for w in input['windows'])
        pred=op.get('predecessorOperationId')
        if pred is not None:
            assert by_op[pred]['endTime'] and stamp(by_op[pred]['endTime'])<=first
        total_minutes+=minutes(first,last)
    for field in ('equipmentId','workerId'):
        for i,a in enumerate(rows):
            for b in rows[i+1:]:
                if a[field]!=b[field]: continue
                first,second=sorted([a,b],key=lambda x:x['startTime'])
                gap=15 if field=='equipmentId' and orders[first['workOrderId']]['productName']!=orders[second['workOrderId']]['productName'] else 0
                assert stamp(first['endTime'])+dt.timedelta(minutes=gap)<=stamp(second['startTime'])
    completed=sum(all(by_op[op['id']]['schedulingStatus']=='SCHEDULED'
                  for op in ops.values() if op['workOrderId']==oid) for oid in orders)
    span=minutes(min(stamp(r['startTime']) for r in rows),max(stamp(r['endTime']) for r in rows)) if rows else 0
    # Use the same qualified CUT/SEW capacity denominator for both strategies.
    windows={(w['equipmentId'],w['starts'],w['ends']) for w in input['windows'] if w['operationCode'] in ('CUT','SEW')}
    capacity=sum(minutes(stamp(a),stamp(b)) for _,a,b in windows)
    return dict(status=run['schedulingStatus'], scheduled=len(rows), totalOperations=len(details),
                onTimeOrders=completed, totalOrders=len(orders), occupiedSpanMinutes=span,
                processingMinutes=total_minutes, capacityMinutes=capacity,
                utilizationPct=100*total_minutes/capacity, hardViolations=0)

def main():
    batch=[
        make_order('ORD1','商务双肩包',2,'16:45',[('CUT',175),('SEW',55)]),
        make_order('RUSH','急单拉链包',5,'10:30',[('CUT',30),('SEW',35)]),
        make_order('ORD2','轻便手提袋',3,'15:00',[('CUT',70),('SEW',35)]),
        make_order('ORD3','轻便手提袋',3,'15:00',[('CUT',45),('SEW',50)]),
    ]
    task=submit('T01-submit',[o['id'] for o in batch])
    base=f"/api/scheduling-tasks/{task['id']}"
    inputs=call('T01-inputs','GET',base+'/inputs',200)
    assert len(inputs['workOrders'])==4 and len(inputs['operations'])==8
    call('comparison-warmup','POST',base+'/compare',200)
    comparisons=[call(f'comparison-{i+1:02}','POST',base+'/compare',200) for i in range(11)]
    comparison=comparisons[-1]
    metrics={key:assert_and_measure(comparison['input'],comparison[key]) for key in ('recommended','baseline')}
    for key in metrics:
        metrics[key]['computeMedianMs']=statistics.median(x[key]['computeNanos'] for x in comparisons)/1e6
    service_median=statistics.median(e['elapsedMs'] for e in events if e['label'].startswith('comparison-') and e['label']!='comparison-warmup')
    normal=call('T01-execute','POST',base+'/execute',201)
    assert normal['result']['schedulingStatus']=='FEASIBLE'
    assert len(normal['result']['details'])==8
    assert call('T01-status','GET',base,200)['algorithmExecuted'] is True
    row=normal['result']['details'][0]
    filtered=call('T01-results-filter','GET',base+f"/results?workOrderId={row['workOrderId']}&equipmentId={row['equipmentId']}&date=2026-12-01&limit=1",200)
    assert len(filtered)==1 and filtered[0]['id']==row['id']
    call('T05-repeat','POST',base+'/execute',409)

    urgent=make_order('INSERT','紧急补产拉链包',5,'17:00',[('CUT',20),('SEW',15)])
    ins=submit('T06-submit',[urgent['id']],start='13:00')
    insert=call('T06-execute','POST',f"/api/scheduling-tasks/{ins['id']}/execute",201)
    assert insert['result']['schedulingStatus']=='FEASIBLE'
    for a in normal['result']['details']:
        for b in insert['result']['details']:
            if a['equipmentId']==b['equipmentId'] or a['workerId']==b['workerId']:
                assert a['endTime']<=b['startTime'] or b['endTime']<=a['startTime']
    assert call('T06-original-unchanged','GET',base+'/results?limit=200',200)==normal['result']['details']

    wrong=make_order('BADSEQ','路线异常包',3,'17:00',[('CUT',8)])
    call('T02-predecessor','POST','/api/operations',409,dict(workOrderId=wrong['id'],
        operationCode='SEW',operationName='SEW',sequenceNo=3,standardProcessingTime=10,
        requiredSkillCode='SEW',predecessorOperationId=None))
    unavailable=make_order('NOSEW','设备不可用测试包',4,'17:00',[('SEW',10),('CUT',10)])
    machines=call('equipment','GET','/api/equipment',200)
    machine=next(x for x in machines if x['equipmentCode']=='DEMO-EQ-002')
    equipment_fields={k:machine[k] for k in ('equipmentCode','equipmentName','equipmentType','status')}
    call('T03-maintenance','PUT',f"/api/equipment/{machine['id']}",200,dict(equipment_fields,status='MAINTENANCE'))
    blocked=submit('T03-submit',[unavailable['id']])
    conflicting=call('T03-execute','POST',f"/api/scheduling-tasks/{blocked['id']}/execute",201)
    assert conflicting['result']['schedulingStatus']=='INFEASIBLE'
    assert {r['conflictReason'] for r in conflicting['result']['details']}=={
        'NO_QUALIFIED_RESOURCE_WINDOW','PREDECESSOR_UNSCHEDULED'}
    call('T03-restore','PUT',f"/api/equipment/{machine['id']}",200,equipment_fields)
    submit('T04-missing-work-order',[999999999],expected=404)
    race_order=make_order('RACE','重复执行测试包',3,'17:00',[('CUT',5)])
    race_task=submit('T05-race-submit',[race_order['id']],start='15:00')
    path=f"/api/scheduling-tasks/{race_task['id']}/execute"
    with concurrent.futures.ThreadPoolExecutor(2) as pool:
        list(pool.map(lambda i:call(f'T05-race-{i}','POST',path,(201,409)),range(2)))
    assert sorted(e['status'] for e in events if e['label'] in ('T05-race-0','T05-race-1'))==[201,409]
    report=dict(run=RUN,passed=True,batch=batch,metrics=metrics,comparisonHttpMedianMs=service_median,
                mainTaskId=task['id'],resultId=normal['resultId'],requestCount=len(events))
    (OUT/'summary.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False,indent=2))

if __name__=='__main__':
    try:
        main()
    finally:
        (OUT/'http.json').write_text(json.dumps(events,ensure_ascii=False,indent=2),encoding='utf-8')
