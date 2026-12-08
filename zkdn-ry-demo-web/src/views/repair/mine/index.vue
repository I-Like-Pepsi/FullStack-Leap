<template>
  <main class="repair-page">
    <header class="repair-header">
      <h1>我的报修</h1>
      <el-button type="primary" :icon="Plus" @click="newOrder">提交报修</el-button>
    </header>

    <section class="repair-panel repair-mine">
      <el-tabs :model-value="tab" @update:model-value="changeTab">
        <el-tab-pane name="orders" label="报修单">
          <template v-if="tab === 'orders'">
            <OrderFilters :filters="filters" :loading="ordersLoading"
              @apply="applyFilters($event, reload)" @clear="clearFilters(reload)" @refresh="reload" />
            <RepairState v-if="ordersLoading && !orders.length" heading="正在加载工单…" loading />
            <RepairState v-else-if="ordersFailed" heading="获取列表失败" tone="error">
              <el-button @click="reload">重试</el-button>
            </RepairState>
            <RepairState v-else-if="!orders.length" :heading="filtered ? '没有符合条件的工单' : '还没有报修记录'">
              <el-button v-if="filtered" @click="clearFilters(reload)">清除条件</el-button>
              <el-button v-if="page > 1" @click="changePage(1)">返回第一页</el-button>
              <el-button v-if="!filtered" type="primary" @click="newOrder">提交报修</el-button>
            </RepairState>
            <OrderTable v-else v-loading="ordersLoading" :aria-busy="ordersLoading" :rows="orders"
              :list-query="listQuery" :sort="sort" @toggle-sort="toggleSort" />
          </template>
        </el-tab-pane>
        <el-tab-pane name="drafts" label="草稿">
          <template v-if="tab === 'drafts'">
            <RepairState v-if="draftsLoading" heading="正在加载草稿" loading />
            <RepairState v-else-if="draftsFailed" heading="草稿读取失败" tone="error">
              <el-button @click="reload">重试</el-button>
            </RepairState>
            <RepairState v-else-if="!drafts.length" heading="暂无草稿">
              <el-button v-if="page > 1" @click="changePage(1)">返回第一页</el-button>
              <el-button type="primary" @click="newOrder">提交报修</el-button>
            </RepairState>
            <div v-else class="repair-table-scroll" tabindex="0" role="region" aria-label="草稿表格">
              <table class="repair-table" aria-label="我的报修草稿">
                <colgroup>
                  <col class="draft-device-column" />
                  <col class="draft-part-column" />
                  <col class="draft-summary-column" />
                  <col class="draft-time-column" />
                  <col />
                </colgroup>
                <thead>
                  <tr>
                    <th scope="col">设备类型</th>
                    <th scope="col">故障部位</th>
                    <th scope="col">故障描述摘要</th>
                    <th scope="col">最近保存时间</th>
                    <th scope="col">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="draft in drafts" :key="draft.draftId">
                    <th scope="row">{{ draft.deviceType ? deviceLabels[draft.deviceType] : '未填写' }}</th>
                    <td>{{ draft.deviceLocation || '未填写' }}</td>
                    <td class="draft-summary">{{ draft.faultSummary || '未填写' }}</td>
                    <td class="repair-nowrap"><time :datetime="draft.savedAt">{{ displayTime(draft.savedAt) }}</time></td>
                    <td class="repair-nowrap">
                      <router-link class="repair-link" :to="{ path: '/repair/submit', query: { draftId: draft.draftId, page, pageSize } }">继续编辑</router-link>
                      <el-button link type="danger" class="draft-delete" :disabled="!!deleting" @click="confirmDelete(draft)">删除草稿</el-button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <RepairState v-if="deleteFailed" heading="删除草稿失败，草稿仍保留" tone="error">
              <el-button :disabled="!!deleting" @click="confirmDelete(deleteFailed)">重试</el-button>
            </RepairState>
          </template>
        </el-tab-pane>
      </el-tabs>
      <div v-if="total > 0 && !loading && !failed" class="repair-pager">
        <el-pagination :current-page="page" :page-size="pageSize" :page-sizes="repairPageSizes" :pager-count="5" :total="total"
          layout="total, sizes, prev, pager, next" @update:current-page="changePage" @update:page-size="changePageSize" />
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { Plus } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { repairApi, repairPageSizes } from '@/api/repair';
import type { DraftSummary, MineOrderRow } from '@/api/repair/types';
import OrderFilters from '../components/OrderFilters.vue';
import OrderTable from '../components/OrderTable.vue';
import RepairState from '../components/RepairState.vue';
import { deviceLabels, displayTime, errorCode } from '../display';
import { useOrderListQuery } from '../order-list-query';
import { useRepairList } from '../useRepairList';
import '../repair.scss';

const route = useRoute();
const router = useRouter();
const tab = computed(() => route.query.tab === 'drafts' ? 'drafts' : 'orders');
const { path, filters, sort, page, pageSize, filtered, listQuery, applyFilters, clearFilters,
  changePage: changeOrderPage, changePageSize: changeOrderPageSize, toggleSort } = useOrderListQuery(false);
const { rows: orders, total: orderTotal, loading: ordersLoading, failed: ordersFailed, load: loadOrders } = useRepairList<MineOrderRow>();
const { rows: drafts, total: draftTotal, loading: draftsLoading, failed: draftsFailed, load: loadDrafts } = useRepairList<DraftSummary>();
const loading = computed(() => tab.value === 'drafts' ? draftsLoading.value : ordersLoading.value);
const failed = computed(() => tab.value === 'drafts' ? draftsFailed.value : ordersFailed.value);
const total = computed(() => tab.value === 'drafts' ? draftTotal.value : orderTotal.value);
const deleting = ref('');
const deleteFailed = ref<DraftSummary>();

function reload() {
  const currentPage = page.value;
  const currentFilters = filters.value;
  const currentSort = sort.value;
  const currentPageSize = pageSize.value;
  return tab.value === 'drafts' ? loadDrafts(() => repairApi.drafts(currentPage, currentPageSize))
    : loadOrders(() => repairApi.mine(currentPage, currentFilters, currentSort, currentPageSize));
}

watch(() => route.query, () => {
  deleteFailed.value = undefined;
  if (route.path === path) void reload();
}, { immediate: true });

function newOrder() {
  return router.push('/repair/submit');
}

function changeTab(value: string | number) {
  return router.replace({ path, query: { tab: value === 'drafts' ? 'drafts' : undefined, pageSize: route.query.pageSize } });
}

function changePage(value: number) {
  return tab.value === 'drafts'
    ? router.replace({ path, query: { tab: 'drafts', page: value, pageSize: route.query.pageSize } })
    : changeOrderPage(value);
}

function changePageSize(value: number) {
  return tab.value === 'drafts'
    ? router.replace({ path, query: { tab: 'drafts', pageSize: value } })
    : changeOrderPageSize(value);
}

async function confirmDelete(draft: DraftSummary) {
  if (deleting.value) return;
  const device = draft.deviceType ? deviceLabels[draft.deviceType] : '未填写';
  try {
    await ElMessageBox.confirm(`确认删除「${device} · ${draft.deviceLocation || '未填写'}」草稿？`, '删除草稿', {
      customClass: 'repair-message-box', modalClass: 'repair-modal-mask', confirmButtonClass: 'repair-danger-confirm', autofocus: false,
      closeOnClickModal: false, confirmButtonText: '删除草稿', cancelButtonText: '取消'
    });
  } catch {
    return;
  }
  if (deleting.value) return;
  deleteFailed.value = undefined;
  deleting.value = draft.draftId;
  try {
    await repairApi.deleteDraft(draft.draftId, draft.version);
    ElMessage.success('草稿已删除');
    if (tab.value !== 'drafts') return;
    if (drafts.value.length === 1 && page.value > 1) {
      await changePage(page.value - 1);
    } else {
      await reload();
    }
  } catch (error) {
    const code = errorCode(error);
    if (code === 40903 || code === 40904 || code === 404) {
      ElMessage.warning(code === 40903 ? '草稿已更新，请查看最新内容后再确认删除' : '草稿已移出列表');
      await reload();
    } else {
      deleteFailed.value = draft;
    }
  } finally {
    deleting.value = '';
  }
}
</script>

<style scoped>
.repair-mine :deep(.el-tabs__header) {
  padding: 0 16px;
  margin-bottom: 0;
}

.draft-delete {
  margin-left: 14px;
}

.draft-summary {
  max-width: 28rem;
  overflow-wrap: anywhere;
}

@media (min-width: 993px) {
  .draft-device-column { width: 12.5%; }
  .draft-part-column { width: 19%; }
  .draft-summary-column { width: 32.5%; }
  .draft-time-column { width: 19%; }

  .repair-mine :deep(.el-tabs__header) {
    margin: 0 18px 12px;
    padding: 0;
  }

  .repair-mine :deep(.el-tabs__item) {
    padding-inline: 18px;
    height: 46px;
  }
}
</style>
