<template>
  <div class="repair-table-scroll" tabindex="0" role="region" :aria-label="operator ? '运维工单表格' : '我的报修单表格'">
    <table class="repair-table" :aria-label="operator ? '运维工单' : '我的报修单'">
      <colgroup>
        <col :class="operator ? 'operator-number' : 'reporter-number'" />
        <col :class="operator ? 'operator-device' : 'reporter-device'" />
        <col v-if="operator" class="operator-part" />
        <col v-if="operator" class="operator-reporter" />
        <col :class="operator ? 'operator-time' : 'reporter-time'" />
        <col :class="operator ? 'operator-status' : 'reporter-status'" />
        <col />
      </colgroup>
      <thead>
        <tr>
          <th scope="col">报修单号</th>
          <th scope="col">设备类型</th>
          <th v-if="operator" scope="col">故障部位</th>
          <th v-if="operator" scope="col">报修人</th>
          <th scope="col" :aria-sort="sort === 'asc' ? 'ascending' : 'descending'">
            <button type="button" class="order-sort-button" @click="$emit('toggleSort')">
              提交时间
              <span class="order-sort-arrows" aria-hidden="true"><i></i><i></i></span>
            </button>
          </th>
          <th scope="col">当前状态</th>
          <th scope="col">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in rows" :key="row.orderNo">
          <th scope="row"><router-link class="repair-link" :to="detailRoute(row.orderNo)">{{ row.orderNo }}</router-link></th>
          <td>{{ deviceLabels[row.deviceType] }}</td>
          <td v-if="operator">{{ row.deviceLocation }}</td>
          <td v-if="operator">{{ row.reporterName }}</td>
          <td class="repair-nowrap"><time :datetime="row.submittedAt">{{ displayTime(row.submittedAt) }}</time></td>
          <td><StatusBadge :status="row.status" /></td>
          <td><router-link class="repair-link" :to="detailRoute(row.orderNo)" :aria-label="'查看详情 ' + row.orderNo">查看详情</router-link></td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import type { LocationQueryRaw } from 'vue-router';
import type { MineOrderRow, OperatorOrderRow, OrderSort } from '@/api/repair/types';
import { deviceLabels, displayTime } from '../display';
import StatusBadge from './StatusBadge.vue';

const props = defineProps<{
  rows: (MineOrderRow & Partial<OperatorOrderRow>)[];
  operator?: boolean;
  listQuery: LocationQueryRaw;
  sort: OrderSort;
}>();
defineEmits<{ toggleSort: [] }>();

function detailRoute(number: string) {
  return { path: '/repair/orders/' + number, query: props.listQuery };
}
</script>

<style scoped>
@media (min-width: 993px) {
  .operator-number { width: 22%; }
  .operator-device { width: 11%; }
  .operator-part { width: 18%; }
  .operator-reporter { width: 10%; }
  .operator-time { width: 18%; }
  .operator-status { width: 11%; }
  .reporter-number { width: 29%; }
  .reporter-device { width: 14.5%; }
  .reporter-time { width: 21%; }
  .reporter-status { width: 17.5%; }
}

.order-sort-button {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  cursor: pointer;
}

.order-sort-button:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 3px;
}

.order-sort-arrows {
  display: grid;
  gap: 3px;
  color: var(--el-text-color-placeholder);
}

.order-sort-arrows i {
  border-inline: 5px solid transparent;
}

.order-sort-arrows i:first-child {
  border-bottom: 6px solid currentColor;
}

.order-sort-arrows i:last-child {
  border-top: 6px solid currentColor;
}

th[aria-sort='ascending'] .order-sort-arrows i:first-child,
th[aria-sort='descending'] .order-sort-arrows i:last-child {
  color: var(--el-color-primary-dark-2);
}
</style>
