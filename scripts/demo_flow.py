"""答辩演示数据一键灌入（只调用公开 HTTP 接口，不直接写库）。

前提：后端已在 http://localhost:8080 启动，且库中是 04_data_seed.sql 的初始数据（全新库或 H2 test profile）。
流程：DEMO-BAG-001 按期初库存台账齐套校验（排产准入按实时库存复核，ADR-014/015）
      → DEMO-BAG-001/002 排产(HYBRID_EDD_SPT) → 发布 12 张派工单 → 裁剪报工与审核 → 启用薪资规则
      → 核算 2026-12（合计 231.50）→ 缝纫留一条待审核报工供现场演示。
同一个库只运行一次：工单被排产任务预约后不能再次提交。
运行：PYTHONIOENCODING=utf-8 python scripts/demo_flow.py
"""
import json, urllib.request, uuid
B = 'http://localhost:8080'
def call(method, path, body=None, headers=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(B + path, data=data, method=method,
                                 headers={'Content-Type': 'application/json', **(headers or {})})
    with urllib.request.urlopen(req) as r:
        return json.loads(r.read().decode('utf-8'))['data']
orders = {o['orderNo']: o['id'] for o in call('GET', '/api/work-orders?limit=50')}
ids = [orders['DEMO-BAG-001'], orders['DEMO-BAG-002']]
# 排产准入按实时库存复核（ADR-014）：种子库带期初库存（ADR-015），DEMO-BAG-001 按台账齐套校验应直接通过
kit = call('POST', f"/api/work-orders/{ids[0]}/kitting-check", {})
assert kit['kittingPassed'], kit
print('kitting DEMO-BAG-001 passed by ledger')
task = call('POST', '/api/scheduling-tasks', {
    'workOrderIds': ids, 'planStartTime': '2026-12-01T08:00:00', 'planEndTime': '2026-12-10T08:00:00',
    'strategyType': 'HYBRID_EDD_SPT', 'remark': '答辩演示',
    'strategyParams': {'priorityFirst': True, 'dueDateToleranceMinutes': 0, 'setupPenaltyMinutes': 10,
                       'balanceLoad': True, 'minimizeIdle': True}},
    {'Idempotency-Key': 'demo-' + uuid.uuid4().hex[:12]})
ex = call('POST', f"/api/scheduling-tasks/{task['id']}/execute")
pub = call('POST', f"/api/scheduling-tasks/{task['id']}/publish")
print('task', task['id'], ex['result']['schedulingStatus'], 'dispatches', pub['dispatchCount'])
d = sorted(pub['dispatches'], key=lambda x: x['id'])
cut = next(x for x in d if x['orderNo'] == 'DEMO-BAG-001' and x['operationCode'] == 'CUT')
cut2 = next(x for x in d if x['orderNo'] == 'DEMO-BAG-002' and x['operationCode'] == 'CUT')
r1 = call('POST', '/api/production-reports', {'workDispatchId': cut['id'], 'actualStartTime': cut['planStartTime'][:19],
    'actualEndTime': cut['planEndTime'][:19], 'actualWorkHours': 1.5, 'reportQty': 120, 'qualifiedQty': 115,
    'defectQty': 5, 'abnormalFlag': True, 'abnormalDesc': '来料色差 5 件'})
call('POST', f"/api/production-reports/{r1['id']}/audit", {'auditStatus': 'APPROVED', 'auditedBy': '班组长'})
r2 = call('POST', '/api/production-reports', {'workDispatchId': cut2['id'], 'actualStartTime': cut2['planStartTime'][:19],
    'actualEndTime': cut2['planEndTime'][:19], 'actualWorkHours': 1.5, 'reportQty': 80, 'qualifiedQty': 80,
    'defectQty': 0, 'abnormalFlag': False})
call('POST', f"/api/production-reports/{r2['id']}/audit", {'auditStatus': 'APPROVED', 'auditedBy': '班组长'})
rule = call('POST', '/api/salary-rules', {'ruleCode': 'R-CUT', 'ruleName': '裁剪计件', 'payMode': 'PIECE',
    'operationCode': 'CUT', 'piecePrice': 1.2, 'defectDeductPrice': 0.5, 'effectiveFrom': '2026-12-01T00:00:00'})
call('POST', f"/api/salary-rules/{rule['id']}/enable")
gen = call('POST', '/api/salary-rules', {'ruleCode': 'R-GENERAL', 'ruleName': '通用计时', 'payMode': 'TIME',
    'hourlyRate': 25, 'effectiveFrom': '2026-12-01T00:00:00'})
call('POST', f"/api/salary-rules/{gen['id']}/enable")
s = call('POST', '/api/salary-settlements/calculate', {'settlePeriod': '2026-12'})
print('settled', s['settledCount'], s['totalAmount'])
# 再提交一张待审核报工，供“待审核”列表展示
sew = next(x for x in d if x['orderNo'] == 'DEMO-BAG-001' and x['operationCode'] == 'SEW')
call('PATCH', f"/api/dispatches/{cut['id']}/status", {'status': 'COMPLETED', 'remark': '5 件次品转返修，人工完工'})
r3 = call('POST', '/api/production-reports', {'workDispatchId': sew['id'], 'actualStartTime': sew['planStartTime'][:19],
    'actualEndTime': sew['planEndTime'][:19], 'actualWorkHours': 3, 'reportQty': 60, 'qualifiedQty': 58,
    'defectQty': 2, 'abnormalFlag': False})
print('pending report', r3['reportNo'])
