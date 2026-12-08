<template>
  <div>
    <el-card class="page-card">
      <div class="toolbar">
        <el-input v-model="productCode" placeholder="成品编码，如 F-001" style="width: 200px" />
        <el-button type="primary" icon="Search" @click="loadTree">展开 BOM</el-button>
        <el-input-number v-model="quantity" :min="1" :max="1000000" />
        <el-button icon="DataAnalysis" @click="loadRequirements">计算物料需求</el-button>
      </div>
      <el-table
        v-loading="loading"
        :data="tree ? [tree] : []"
        row-key="_key"
        :tree-props="{ children: 'children' }"
        default-expand-all
        border
      >
        <el-table-column prop="materialCode" label="物料编码" width="200" />
        <el-table-column prop="materialName" label="物料名称" min-width="140" />
        <el-table-column prop="specification" label="规格型号" min-width="160" show-overflow-tooltip />
        <el-table-column prop="bomLevel" label="层级" width="60" />
        <el-table-column prop="baseUom" label="单位" width="60" />
        <el-table-column prop="qtyPer" label="单位用量" width="90" />
        <el-table-column label="损耗率" width="80">
          <template #default="{ row }">{{ row.lossRate == null ? '' : (Number(row.lossRate) * 100).toFixed(0) + '%' }}</template>
        </el-table-column>
        <el-table-column prop="qtyWithLoss" label="含损耗用量" width="100" />
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
      </el-table>
    </el-card>

    <el-card v-if="requirements.length">
      <template #header>生产 {{ quantity }} 个 {{ productCode }} 的物料需求（已含各级损耗）</template>
      <el-table :data="requirements" border stripe>
        <el-table-column prop="materialCode" label="物料编码" width="110" />
        <el-table-column prop="materialName" label="物料名称" min-width="140" />
        <el-table-column prop="specification" label="规格型号" min-width="160" />
        <el-table-column prop="baseUom" label="单位" width="70" />
        <el-table-column prop="requiredQty" label="需求数量" width="120" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { bomTree, bomRequirements } from '@/api/masterData'

const productCode = ref('F-001')
const quantity = ref(100)
const tree = ref(null)
const requirements = ref([])
const loading = ref(false)

async function loadTree() {
  loading.value = true
  try {
    tree.value = withKeys(await bomTree(productCode.value))
  } finally {
    loading.value = false
  }
}

// 同一物料可挂在多个父件下（如缝纫线），用 父路径/编码 作为树表唯一 key
function withKeys(node, parent = '') {
  node._key = parent ? `${parent}/${node.materialCode}` : node.materialCode
  node.children?.forEach((c) => withKeys(c, node._key))
  return node
}

async function loadRequirements() {
  requirements.value = await bomRequirements(productCode.value, quantity.value)
}

onMounted(loadTree)
</script>
