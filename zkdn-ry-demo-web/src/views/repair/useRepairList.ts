import { onScopeDispose, shallowRef } from 'vue';
import type { RepairPage } from '@/api/repair/types';

export function useRepairList<T>() {
  const rows = shallowRef<T[]>([]);
  const total = shallowRef(0);
  const loading = shallowRef(true);
  const failed = shallowRef(false);
  let revision = 0;

  async function load(read: () => Promise<RepairPage<T>>) {
    const current = ++revision;
    loading.value = true;
    failed.value = false;
    try {
      const page = await read();
      if (current === revision) {
        rows.value = page.rows;
        total.value = page.total;
      }
    } catch {
      if (current === revision) {
        failed.value = true;
      }
    } finally {
      if (current === revision) {
        loading.value = false;
      }
    }
  }

  onScopeDispose(() => { revision += 1; });
  return { rows, total, loading, failed, load };
}
