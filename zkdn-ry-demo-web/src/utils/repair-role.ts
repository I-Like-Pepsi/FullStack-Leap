export function getRepairRole(roles: readonly string[]) {
  const reporter = roles.includes('repair_reporter');
  const operator = roles.includes('repair_operator');
  if (reporter === operator) {
    return undefined;
  }
  return operator ? 'operator' : 'reporter';
}
