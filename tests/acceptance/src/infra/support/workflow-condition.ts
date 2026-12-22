import { Workflow } from './deploy-workflow';

// Evaluates the `if` of a job of a workflow for a given run, with the part of GitHub's expression language the deploy
// workflow uses: `&&`, `||`, `!`, parentheses, `==`, `!=`, string literals, `true`/`false`, context paths (`needs.x.result`,
// `inputs.y`, `github.ref`) and the status function `cancelled()`. A token it doesn't know throws, so a new kind of
// condition is noticed instead of read wrongly. (TC-6.3.x)

export interface Run {
  event: 'push' | 'workflow_dispatch';
  ref: string;
  /** Result of every job the prod job can name in `needs.<job>.result`: success, failure, cancelled or skipped. */
  results: Record<string, string>;
  /** Output `class` of the job `changes`. */
  changeClass: string;
  /** Manual inputs; ignored for a push. */
  inputs?: { deploy_prod: boolean; override_reason: string };
  cancelled?: boolean;
}

type Value = string | boolean;

function tokenise(source: string): string[] {
  const tokens = source.match(/'[^']*'|&&|\|\||==|!=|[()!]|[A-Za-z_][\w.\-]*(?:\(\))?/g) ?? [];
  const rest = source.replace(/'[^']*'|&&|\|\||==|!=|[()!]|[A-Za-z_][\w.\-]*(?:\(\))?|\s+/g, '');
  if (rest !== '') throw new Error(`Unknown token in condition: ${rest}`);
  return tokens;
}

function contextValue(path: string, run: Run): Value {
  const inputs = run.event === 'workflow_dispatch' ? run.inputs ?? { deploy_prod: true, override_reason: '' } : { deploy_prod: false, override_reason: '' };
  const parts = path.split('.');
  if (path === 'github.ref') return run.ref;
  if (path === 'github.event_name') return run.event;
  if (parts[0] === 'inputs' && parts.length === 2) return (inputs as Record<string, Value>)[parts[1]] ?? '';
  if (parts[0] === 'needs' && parts[2] === 'result') return run.results[parts[1]] ?? 'skipped';
  if (path === 'needs.changes.outputs.class') return run.changeClass;
  throw new Error(`Unknown context value in condition: ${path}`);
}

function evaluate(source: string, run: Run): boolean {
  const tokens = tokenise(source);
  let i = 0;
  const peek = () => tokens[i];
  const take = () => tokens[i++];
  const truthy = (v: Value) => v !== '' && v !== false;

  function primary(): Value {
    const t = take();
    if (t === '(') {
      const v = or();
      if (take() !== ')') throw new Error('Missing ) in condition');
      return v;
    }
    if (t === '!') return !truthy(primary());
    if (t === undefined) throw new Error('Condition ends too early');
    if (t.startsWith("'")) return t.slice(1, -1);
    if (t === 'true') return true;
    if (t === 'false') return false;
    if (t === 'cancelled()') return run.cancelled === true;
    return contextValue(t, run);
  }
  function comparison(): Value {
    const left = primary();
    if (peek() === '==' || peek() === '!=') {
      const op = take();
      const right = primary();
      // GitHub compares strings without regard to case; a missing input counts as ''.
      const same = String(left).toLowerCase() === String(right).toLowerCase();
      return op === '==' ? same : !same;
    }
    return left;
  }
  function and(): Value {
    let v = comparison();
    while (peek() === '&&') {
      take();
      const right = comparison();
      v = truthy(v) && truthy(right);
    }
    return v;
  }
  function or(): Value {
    let v = and();
    while (peek() === '||') {
      take();
      const right = and();
      v = truthy(v) || truthy(right);
    }
    return v;
  }
  const result = or();
  if (i !== tokens.length) throw new Error(`Unexpected ${tokens[i]} in condition`);
  return truthy(result);
}

const STATUS_FUNCTION = /\b(cancelled|success|failure|always)\(\)/;

/**
 * True when the job runs in this run. A job whose condition has no status function runs only if every job it needs
 * succeeded (GitHub's implicit `success()`); a job without a condition likewise.
 */
export function jobRuns(workflow: Workflow, jobName: string, run: Run): boolean {
  const job = workflow.jobs[jobName];
  if (!job) throw new Error(`No job ${jobName}; the workflow has: ${workflow.jobOrder.join(', ')}`);
  const needsSucceeded = job.needs.every((n) => (run.results[n] ?? 'skipped') === 'success');
  if (job.condition === undefined) return needsSucceeded;
  const ok = evaluate(job.condition, run);
  return STATUS_FUNCTION.test(job.condition) ? ok : ok && needsSucceeded;
}
