<template>
  <span class="repair-status" :data-status="status">{{ statusLabels[status] }}</span>
</template>

<script setup lang="ts">
import type { RepairStatus } from '@/api/repair/types';
import { statusLabels } from '../display';

defineProps<{ status: RepairStatus }>();
</script>
