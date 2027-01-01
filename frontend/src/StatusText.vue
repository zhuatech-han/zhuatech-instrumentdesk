<!-- 知华科技（上海如静知华信息科技有限公司） · https://www.zhuatech.cn/ · 商业授权微信 zhuatech / zhuatech2 -->
<script setup>
defineProps({ text: { type: String, required: true } });
</script>
<template>
  <span
    class="record-status"
    :class="{
      'record-status--success': [
        '成功',
        '启用',
        '可预约',
        '已完成',
        '开放',
        '使用中',
      ].includes(text),
      'record-status--pending': ['待审核', '待支付', '维护', '待到场'].includes(
        text,
      ),
      'record-status--error': ['失败', '拒绝', '爽约', '已满'].includes(text),
    }"
    ><i class="record-status-dot" aria-hidden="true"></i>{{ text || "—" }}</span
  >
</template>
