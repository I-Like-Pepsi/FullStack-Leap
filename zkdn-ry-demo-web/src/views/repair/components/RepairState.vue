<template>
  <div class="repair-state" :data-tone="loading ? 'info' : tone" :role="loading ? 'status' : tone === 'error' ? 'alert' : undefined">
    <div class="repair-state-title">
      <el-icon class="repair-state-icon" aria-hidden="true"><component :is="icons[loading ? 'info' : tone]" /></el-icon>
      <strong>{{ heading }}</strong>
    </div>
    <p v-if="description">{{ description }}</p>
    <div v-if="$slots.default" class="repair-state-actions"><slot /></div>
  </div>
</template>

<script setup lang="ts">
import { Document, InfoFilled, WarningFilled } from '@element-plus/icons-vue';

const icons = { empty: Document, info: InfoFilled, error: WarningFilled, warning: WarningFilled };
withDefaults(defineProps<{ heading: string; description?: string; loading?: boolean; tone?: keyof typeof icons }>(), { tone: 'empty' });
</script>
