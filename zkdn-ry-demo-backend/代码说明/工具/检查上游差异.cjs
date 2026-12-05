#!/usr/bin/env node
'use strict';

/**
 * 三方文件检查：基线时上游、当前上游、当前脚手架。
 * 默认只输出路径与判断，不复制文件、不执行 SQL、不显示配置正文。
 * 显式 --save-baseline 仅创建新基线，不能代替人工验收，也不覆盖历史基线。
 */
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFileSync } = require('node:child_process');

const defaultExcludes = [
  '.git', 'node_modules', 'target', 'dist', 'logs', '.idea', '.claude',
  '.codex', '.ai', '.planning', '代码说明'
];
const pairDefinitions = [
  { name: 'backend', upstream: 'RuoYi-Vue-Plus', scaffold: 'zkdn-ry-demo-backend' },
  { name: 'web', upstream: 'plus-ui', scaffold: 'zkdn-ry-demo-web' }
];

/** 遍历普通文件，不跟随符号链接，摘要使用原始字节，保留换行差异。 */
function collectHashes(root, excludes, relative = '', result = {}) {
  for (const entry of fs.readdirSync(path.join(root, relative), { withFileTypes: true })) {
    if (excludes.has(entry.name) || entry.name === '.flattened-pom.xml' || entry.name.endsWith('.log')) continue;
    const next = path.join(relative, entry.name);
    if (entry.isDirectory()) collectHashes(root, excludes, next, result);
    else if (entry.isFile()) {
      result[next.split(path.sep).join('/')] = crypto.createHash('sha256')
        .update(fs.readFileSync(path.join(root, next))).digest('hex');
    }
  }
  return result;
}

/**
 * undefined 代表文件缺失。只判断内容关系，不推断合并权限和功能兼容性。
 * 返回 null 的文件没有任何变化；删除也必须由维护者核对引用后决定。
 */
function classify(base, upstream, local) {
  if (upstream === base && local === base) return null;
  if (upstream === local) return '两端已一致，仍需验收';
  if (upstream === base) return base === undefined ? '本地新增，保留并审查' : '本地定制或删除，保留并审查';
  if (local === base) {
    if (upstream === undefined) return '上游删除候选，先查引用';
    return base === undefined ? '上游新增候选' : '上游修改候选';
  }
  return '两端均改，需人工三方合并';
}

/** 只读取 Git 元数据；基线仅允许关联到干净的上游提交。 */
function gitInfo(directory) {
  const read = args => execFileSync('git', ['-C', directory, ...args], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] }).trim();
  return {
    commit: read(['rev-parse', 'HEAD']),
    branch: read(['branch', '--show-current']),
    remote: read(['remote', 'get-url', 'origin']),
    clean: read(['status', '--porcelain']).length === 0
  };
}

/** 显式参数解析，拒绝未知选项，避免把拼写错误误当作成功检查。 */
function parseArgs(args) {
  const result = {};
  for (let i = 0; i < args.length; i++) {
    const flag = args[i];
    if (flag === '--help') { result.help = true; continue; }
    if (!['--root', '--baseline', '--save-baseline'].includes(flag)) throw new Error(`未知参数：${flag}`);
    if (!args[i + 1] || args[i + 1].startsWith('--')) throw new Error(`参数缺少路径：${flag}`);
    result[flag.slice(2)] = args[++i];
  }
  return result;
}

function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help) {
    console.log('用法：node 检查上游差异.cjs [--root 工作区] [--baseline 历史基线] [--save-baseline 新文件]');
    console.log('默认只读检查。保存参数只创建新快照，应在完整合并和验收后手工使用。');
    return;
  }
  const workspace = path.resolve(args.root || path.join(__dirname, '../../..'));
  const baselinePath = path.resolve(args.baseline || path.join(__dirname, '../基线/上游同步基线-2026-10-25.json'));
  const savePath = args['save-baseline'] && path.resolve(args['save-baseline']);
  if (savePath && fs.existsSync(savePath)) throw new Error('目标基线已存在，拒绝覆盖；请使用新的版本文件名。');
  const baseline = savePath ? null : JSON.parse(fs.readFileSync(baselinePath, 'utf8').replace(/^\uFEFF/, ''));
  const excludes = new Set(baseline?.excludes || defaultExcludes);
  const pairs = pairDefinitions.map(pair => {
    const upstreamRoot = path.join(workspace, pair.upstream);
    const scaffoldRoot = path.join(workspace, pair.scaffold);
    const upstreamHashes = collectHashes(upstreamRoot, excludes);
    const scaffoldHashes = collectHashes(scaffoldRoot, excludes);
    return {
      ...pair,
      git: gitInfo(upstreamRoot),
      counts: { upstream: Object.keys(upstreamHashes).length, scaffold: Object.keys(scaffoldHashes).length },
      upstreamHashes,
      scaffoldHashes
    };
  });

  if (savePath) {
    if (pairs.some(pair => !pair.git.clean)) throw new Error('上游工作区有未提交变化，不能将当前内容记为干净提交基线。');
    const snapshot = {
      schemaVersion: 1,
      capturedAt: new Date().toISOString(),
      timezone: 'Asia/Shanghai',
      scope: '本地源码与脚手架的文件摘要；不证明远端最新、实库状态或功能验收',
      algorithm: 'SHA-256/raw-bytes',
      excludes: [...excludes],
      excludedFiles: ['.flattened-pom.xml', '*.log'],
      pairs
    };
    fs.mkdirSync(path.dirname(savePath), { recursive: true });
    fs.writeFileSync(savePath, JSON.stringify(snapshot, null, 2) + '\n', { encoding: 'utf8', flag: 'wx' });
    console.log(`已创建新基线：${savePath}`);
    console.log('只保存摘要，未合并代码；请在台账如实记录验收结果。');
    return;
  }

  if (baseline.schemaVersion !== 1 || baseline.algorithm !== 'SHA-256/raw-bytes') throw new Error('不支持的基线格式。');
  console.log(`基线：${baselinePath}`);
  console.log(`工作区：${workspace}`);
  console.log('只读检查：未复制、删除或修改应用文件。');
  for (const pair of pairs) {
    const old = baseline.pairs.find(candidate => candidate.name === pair.name);
    if (!old || old.upstream !== pair.upstream || old.scaffold !== pair.scaffold) throw new Error(`基线项目映射不匹配：${pair.name}`);
    const allPaths = [...new Set([
      ...Object.keys(old.upstreamHashes), ...Object.keys(pair.upstreamHashes), ...Object.keys(pair.scaffoldHashes)
    ])].sort();
    console.log(`\n${pair.name}：基线上游 ${old.git.commit} → 当前 ${pair.git.commit}`);
    console.log(`上游 ${pair.counts.upstream} 文件；脚手架 ${pair.counts.scaffold} 文件；上游工作区${pair.git.clean ? '干净' : '有未提交变化，先核查'}`);
    const summary = {};
    for (const file of allPaths) {
      const category = classify(old.upstreamHashes[file], pair.upstreamHashes[file], pair.scaffoldHashes[file]);
      if (!category) continue;
      summary[category] = (summary[category] || 0) + 1;
      const localSince = old.scaffoldHashes[file] !== pair.scaffoldHashes[file] ? '；脚手架较快照有变化' : '';
      console.log(`- ${category}：${file}${localSince}`);
    }
    if (Object.keys(summary).length === 0) console.log('没有文件差异。');
    else console.log('汇总：' + Object.entries(summary).map(([key, value]) => `${key} ${value}`).join('；'));
  }
}

module.exports = { classify, collectHashes, parseArgs };
if (require.main === module) {
  try { main(); }
  catch (error) {
    console.error(`检查失败：${error.message}`);
    process.exitCode = 1;
  }
}
