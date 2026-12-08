<template>
  <main class="repair-page">
    <header class="repair-header"><h1>工单列表</h1></header>
    <section class="repair-panel">
      <OrderFilters operator :filters="filters" :loading="loading"
        @apply="applyFilters($event, reload)" @clear="clearFilters(reload)" @refresh="reload" />
    </section>
    <section class="repair-panel orders-results">
      <RepairState v-if="loading && !rows.length" heading="正在加载工单…" loading />
      <RepairState v-else-if="failed" heading="获取列表失败" tone="error">
        <el-button @click="reload">重试</el-button>
      </RepairState>
      <RepairState v-else-if="!rows.length" :heading="filtered ? '没有符合条件的工单' : '暂无工单'">
        <el-button v-if="filtered" @click="clearFilters(reload)">清除条件</el-button>
        <el-button v-if="page > 1" @click="changePage(1)">返回第一页</el-button>
      </RepairState>
      <template v-else>
        <OrderTable v-loading="loading" :aria-busy="loading" :rows="rows" :list-query="listQuery" :sort="sort"
          operator @toggle-sort="toggleSort" />
        <div v-if="!loading" class="repair-pager">
          <el-pagination :current-page="page" :page-size="pageSize" :page-sizes="repairPageSizes" :pager-count="5" :total="total"
            layout="total, sizes, prev, pager, next" @update:current-page="changePage" @update:page-size="changePageSize" />
        </div>
      </template>
    </section>
  </main>
</template>

<script setup lang="ts">
import { watch } from 'vue';
import { useRoute } from 'vue-router';
import { repairApi, repairPageSizes } from '@/api/repair';
import type { OperatorOrderRow } from '@/api/repair/types';
import OrderFilters from '../components/OrderFilters.vue';
import OrderTable from '../components/OrderTable.vue';
import RepairState from '../components/RepairState.vue';
import { useOrderListQuery } from '../order-list-query';
import { useRepairList } from '../useRepairList';
import '../repair.scss';

const route = useRoute();
const { path, filters, sort, page, pageSize, filtered, listQuery,
  applyFilters, clearFilters, changePage, changePageSize, toggleSort } = useOrderListQuery(true);
const { rows, total, loading, failed, load } = useRepairList<OperatorOrderRow>();

function reload() {
  const currentPage = page.value;
  const currentFilters = filters.value;
  const currentSort = sort.value;
  const currentPageSize = pageSize.value;
  return load(() => repairApi.orders(currentPage, currentFilters, currentSort, currentPageSize));
}

watch(() => route.query, () => {
  if (route.path === path) void reload();
}, { immediate: true });
</script>

<style scoped>
@media (min-width: 993px) {
  .orders-results {
    padding-top: 14px;
  }
}
</style>
