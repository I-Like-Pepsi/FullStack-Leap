<template>
  <main class="repair-page">
    <header class="repair-header">
      <h1>状态概览</h1>
      <el-button :icon="Refresh" :loading="loading" @click="reload">刷新</el-button>
    </header>

    <section v-if="failed || !overview" class="repair-panel overview-feedback">
      <RepairState v-if="failed" heading="统计暂不可用" tone="error"
        :description="lastUpdated ? '保留上次统计 · 更新时间 ' + displayTime(lastUpdated) + '（北京时间）' : undefined">
        <el-button :loading="loading" @click="reload">重试</el-button>
      </RepairState>
      <RepairState v-else heading="正在加载统计" loading />
    </section>

    <div v-if="overview" class="overview-grid" :aria-busy="loading">
      <section class="repair-panel metric metric-today">
        <el-icon class="metric-icon" aria-hidden="true"><Calendar /></el-icon>
        <div><h2>今日新增报修数</h2><strong>{{ overview.todayNew }}</strong></div>
        <p class="repair-muted metric-date">统计日期&nbsp; <time :datetime="overview.businessDate">{{ overview.businessDate }}</time>（北京时间）</p>
      </section>
      <router-link v-for="metric in metrics" :key="metric.status" class="repair-panel metric metric-link"
        :data-status="metric.status" :to="{ path: '/repair/ops/orders', query: { status: metric.status } }">
        <el-icon class="metric-icon" aria-hidden="true">
          <svg-icon v-if="metric.status === 'REPAIRING'" icon-class="tool" />
          <component :is="metric.icon" v-else />
        </el-icon>
        <div>
          <h2>{{ statusLabels[metric.status] }}</h2>
          <strong>{{ overview[metric.key] }}</strong>
          <span class="metric-cta">查看工单</span>
        </div>
        <el-icon class="metric-arrow" aria-hidden="true"><ArrowRight /></el-icon>
      </router-link>
    </div>
  </main>
</template>

<script setup lang="ts">
import { ArrowRight, Calendar, Check, Clock, Refresh, Warning } from '@element-plus/icons-vue';
import { onMounted, ref } from 'vue';
import { repairApi } from '@/api/repair';
import type { Overview } from '@/api/repair/types';
import RepairState from '../components/RepairState.vue';
import { displayTime, statusLabels } from '../display';
import '../repair.scss';

const metrics = [
  { status: 'PENDING', key: 'pending', icon: Clock },
  { status: 'REPAIRING', key: 'repairing', icon: null },
  { status: 'COMPLETED', key: 'completed', icon: Check },
  { status: 'UNREPAIRABLE', key: 'unrepairable', icon: Warning }
] as const;

const overview = ref<Overview>();
const lastUpdated = ref('');
const loading = ref(false);
const failed = ref(false);

async function reload() {
  if (loading.value) return;
  loading.value = true;
  try {
    overview.value = await repairApi.overview();
    lastUpdated.value = new Date().toISOString();
    failed.value = false;
  } catch {
    failed.value = true;
  } finally {
    loading.value = false;
  }
}

onMounted(reload);
</script>

<style scoped>
.overview-feedback {
  margin-bottom: 16px;
}

.overview-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.metric {
  margin: 0;
  padding: 16px 24px;
}

.metric h2 {
  margin-bottom: 8px;
  font-size: 16px;
}

.metric strong {
  display: block;
  margin-bottom: 8px;
  font-size: 34px;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.metric-today {
  grid-column: 1 / -1;
}

.metric-today strong,
.metric-cta {
  color: var(--el-color-primary);
}

.metric-icon,
.metric-arrow {
  display: none;
}

@media (min-width: 993px) {
  .metric {
    position: relative;
    display: flex;
    align-items: flex-start;
    gap: 12px;
    padding: 14px 22px;
    --metric-color: var(--el-color-primary-dark-2);
    --metric-icon-bg: var(--el-color-primary-light-9);
  }

  .metric-today { min-height: 128px; }

  .metric-link { padding-inline: 12px; }

  .metric-icon {
    display: inline-flex;
    flex: 0 0 auto;
    width: 34px;
    height: 34px;
    border-radius: 8px;
    font-size: 17px;
    color: var(--metric-color);
    background: var(--metric-icon-bg);
  }

  .metric-today .metric-icon {
    width: 42px;
    height: 42px;
  }

  .metric strong,
  .metric-link[data-status] strong { color: var(--el-text-color-primary); }

  .metric-link[data-status='PENDING'] {
    --metric-color: var(--el-color-warning-dark-2);
    --metric-icon-bg: var(--el-color-warning-light-9);
  }

  .metric-link[data-status='COMPLETED'] {
    --metric-color: var(--el-color-success-dark-2);
    --metric-icon-bg: var(--el-color-success-light-9);
  }

  .metric-link[data-status='UNREPAIRABLE'] {
    --metric-color: var(--el-color-danger-dark-2);
    --metric-icon-bg: var(--el-color-danger-light-9);
  }

  .metric-date { margin-inline-start: auto; }

  .metric-arrow {
    display: inline-flex;
    margin: 7px 0 0 auto;
    color: var(--el-color-primary-dark-2);
  }

  .metric-cta { color: var(--el-color-primary-dark-2); }
}

@media (max-width: 992px) {
  .metric-link[data-status='PENDING'] strong { color: var(--el-color-warning-dark-2); }
  .metric-link[data-status='REPAIRING'] strong { color: var(--el-color-primary-dark-2); }
  .metric-link[data-status='COMPLETED'] strong { color: var(--el-color-success-dark-2); }
  .metric-link[data-status='UNREPAIRABLE'] strong { color: var(--el-color-danger-dark-2); }
}

.metric-link:hover {
  border-color: var(--el-color-primary);
}

.metric-cta {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
}
</style>
