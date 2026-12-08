<template>
  <el-card>
    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="上传《箱包BOM与物料主数据模板.xlsx》，系统读取「物料主数据」「BOM清单」两张 Sheet，按编码新增或更新；任一行校验失败则整体不导入。"
      style="margin-bottom: 16px"
    />
    <el-upload drag :auto-upload="false" :limit="1" accept=".xlsx" :on-change="onChange" :on-remove="() => (file = null)">
      <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
      <div class="el-upload__text">拖拽文件到此处，或<em>点击选择</em></div>
      <template #tip><div class="el-upload__tip">仅支持 .xlsx，最大 10MB</div></template>
    </el-upload>
    <el-button type="primary" :disabled="!file" :loading="uploading" style="margin-top: 12px" @click="submit">开始导入</el-button>

    <el-descriptions v-if="result" title="导入结果" :column="4" border style="margin-top: 16px">
      <el-descriptions-item label="物料新增">{{ result.materialInserted }}</el-descriptions-item>
      <el-descriptions-item label="物料更新">{{ result.materialUpdated }}</el-descriptions-item>
      <el-descriptions-item label="BOM 新增">{{ result.bomInserted }}</el-descriptions-item>
      <el-descriptions-item label="BOM 更新">{{ result.bomUpdated }}</el-descriptions-item>
    </el-descriptions>
  </el-card>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { importBomMaterial } from '@/api/masterData'

const file = ref(null)
const uploading = ref(false)
const result = ref(null)

function onChange(uploadFile) {
  file.value = uploadFile.raw
}

async function submit() {
  uploading.value = true
  try {
    result.value = await importBomMaterial(file.value)
    ElMessage.success('导入成功')
  } finally {
    uploading.value = false
  }
}
</script>
