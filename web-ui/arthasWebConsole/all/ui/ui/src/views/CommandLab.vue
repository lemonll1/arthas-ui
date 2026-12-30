<script setup lang="ts">
import {
  BeakerIcon,
  BookOpenIcon,
  CheckCircleIcon,
  ClipboardCopyIcon,
  ClockIcon,
  CodeIcon,
  ExclamationIcon,
  PlayIcon,
  RefreshIcon,
  TerminalIcon,
  TrashIcon,
} from "@heroicons/vue/outline";
import { computed, onMounted, ref } from "vue";
import { t } from "@/i18n";
import {
  executeCommand,
  type ArthasResult,
  type CommandOutcome,
} from "@/services/arthasApi";

type ValueRow = { key: string; value: string };

const HISTORY_KEY = "arthas.command-lab.history.v1";
const presets = computed(() => [
  { label: t("commandLab.presets.version"), command: "version", hint: t("commandLab.presets.versionHint") },
  { label: "JVM", command: "jvm", hint: t("commandLab.presets.jvmHint") },
  { label: t("commandLab.presets.threads"), command: "thread -n 5", hint: t("commandLab.presets.threadsHint") },
  { label: t("commandLab.presets.findClass"), command: "sc -d java.lang.String", hint: t("commandLab.presets.findClassHint") },
  { label: t("commandLab.presets.sysprop"), command: "sysprop java.version", hint: t("commandLab.presets.syspropHint") },
  { label: t("commandLab.presets.options"), command: "options", hint: t("commandLab.presets.optionsHint") },
]);

const command = ref("version");
const timeoutSeconds = ref(30);
const running = ref(false);
const outcome = ref<CommandOutcome | null>(null);
const history = ref<string[]>([]);
const errorMessage = ref("");
const copied = ref(false);
const rawMode = ref(false);
const outputFilter = ref("");
let requestSequence = 0;

function loadHistory() {
  try {
    const parsed = JSON.parse(localStorage.getItem(HISTORY_KEY) || "[]");
    if (Array.isArray(parsed)) {
      history.value = parsed.filter((item) => typeof item === "string").slice(0, 10);
    }
  } catch (_error) {
    history.value = [];
  }
}

function remember(value: string) {
  const next = [value, ...history.value.filter((item) => item !== value)].slice(0, 10);
  history.value = next;
  localStorage.setItem(HISTORY_KEY, JSON.stringify(next));
}

function clearHistory() {
  history.value = [];
  localStorage.removeItem(HISTORY_KEY);
}

function pretty(value: unknown) {
  if (typeof value === "string") return value;
  try {
    return JSON.stringify(value, null, 2);
  } catch (_error) {
    return String(value);
  }
}

function display(value: unknown) {
  if (value === null || value === undefined || value === "") return "—";
  if (typeof value === "object") return pretty(value);
  return String(value);
}

const visibleResults = computed<ArthasResult[]>(() => {
  if (!outcome.value) return [];
  return outcome.value.results.filter(
    (result) =>
      result.type !== "status" &&
      Object.keys(result).some((key) => key !== "jobId"),
  );
});

const primaryResult = computed(() => visibleResults.value[0]);
const primaryType = computed(() => String(primaryResult.value?.type || ""));
const filterText = computed(() => outputFilter.value.trim().toLowerCase());

function matchesFilter(...values: unknown[]) {
  return (
    !filterText.value ||
    values.some((value) => display(value).toLowerCase().includes(filterText.value))
  );
}

const jvmGroups = computed(() => {
  const result = primaryResult.value;
  if (!result?.jvmInfo || typeof result.jvmInfo !== "object") return [];
  return Object.entries(result.jvmInfo as Record<string, ArthasResult[]>);
});

const propertyRows = computed<ValueRow[]>(() => {
  const result = primaryResult.value;
  if (!result || !["sysprop", "sysenv"].includes(String(result.type))) return [];
  const source = (result.props || result.env || result) as Record<string, unknown>;
  return Object.entries(source)
    .map(([key, value]) => ({ key, value: display(value) }))
    .filter((row) => matchesFilter(row.key, row.value));
});

const busyThreads = computed(() => {
  const result = primaryResult.value;
  if (!result || !Array.isArray(result.busyThreads)) return [];
  return (result.busyThreads as Record<string, unknown>[]).map((thread) => ({
    id: display(thread.id),
    name: display(thread.name),
    state: display(thread.state),
    cpu: `${Number(thread.cpu || 0).toFixed(1)}%`,
    stack: Array.isArray(thread.stackTrace)
      ? (thread.stackTrace as Record<string, unknown>[])
          .slice(0, 8)
          .map(
            (frame) =>
              `${display(frame.className)}.${display(frame.methodName)}(${display(
                frame.fileName,
              )}:${display(frame.lineNumber)})`,
          )
          .join("\n")
      : "",
  }));
});

const jadResult = computed(() =>
  visibleResults.value.find((item) => item.type === "jad"),
);

const structuredView = computed(() =>
  ["version", "jvm", "thread", "sysprop", "sysenv", "jad"].includes(primaryType.value),
);

function validateCommand(value: string) {
  if (/[\r\n]/.test(value)) return t("commandLab.singleCommandOnly");
  if (/^(stop|shutdown)(?:\s|$)/i.test(value)) {
    return t("commandLab.stopBlocked");
  }
  return "";
}

async function run(selected?: string) {
  const value = (selected ?? command.value).trim();
  if (!value || running.value) return;
  const invalid = validateCommand(value);
  if (invalid) {
    errorMessage.value = invalid;
    return;
  }

  command.value = value;
  errorMessage.value = "";
  outcome.value = null;
  rawMode.value = false;
  copied.value = false;
  outputFilter.value = "";
  running.value = true;
  const sequence = ++requestSequence;

  try {
    const result = await executeCommand(value, {
      execTimeout: Math.max(5, timeoutSeconds.value) * 1000,
    });
    if (sequence !== requestSequence) return;
    outcome.value = result;
    remember(value);
  } catch (error) {
    if (sequence !== requestSequence) return;
    errorMessage.value = error instanceof Error ? error.message : String(error);
  } finally {
    if (sequence === requestSequence) running.value = false;
  }
}

async function copyResult() {
  if (!outcome.value) return;
  const text = rawMode.value
    ? pretty(outcome.value.response)
    : visibleResults.value.map((item) => pretty(item)).join("\n\n");
  try {
    await navigator.clipboard.writeText(text || pretty(outcome.value.response));
    copied.value = true;
    window.setTimeout(() => (copied.value = false), 1500);
  } catch (_error) {
    errorMessage.value = t("commandLab.clipboardFailed");
  }
}

onMounted(loadHistory);
</script>

<template>
  <div class="mx-auto max-w-[1440px] space-y-6 p-4 sm:p-6 lg:p-8">
    <section class="relative overflow-hidden rounded-3xl bg-slate-900 px-6 py-7 text-white shadow-xl shadow-slate-300/40 sm:px-8">
      <div class="absolute -right-16 -top-24 h-64 w-64 rounded-full bg-sky-500/20 blur-3xl"></div>
      <div class="relative flex flex-col gap-6 lg:flex-row lg:items-end lg:justify-between">
        <div class="max-w-3xl">
          <div class="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-sky-100 ring-1 ring-white/20">
            <TerminalIcon class="h-4 w-4" />
            {{ t("commandLab.eyebrow") }}
          </div>
          <h1 class="mt-4 text-3xl font-bold">{{ t("commandLab.title") }}</h1>
          <p class="mt-3 text-sm leading-6 text-slate-100">
            {{ t("commandLab.description") }}
          </p>
        </div>
        <div class="flex items-center gap-2 text-xs font-medium text-slate-200">
          {{ t("commandLab.timeout") }}
          <select v-model.number="timeoutSeconds" class="rounded-lg border border-white/15 bg-white/10 px-2 py-1.5 text-sm text-white outline-none" :aria-label="t('commandLab.timeoutAria')">
            <option class="text-slate-900" :value="10">{{ t("commandLab.seconds", { count: 10 }) }}</option>
            <option class="text-slate-900" :value="30">{{ t("commandLab.seconds", { count: 30 }) }}</option>
            <option class="text-slate-900" :value="60">{{ t("commandLab.seconds", { count: 60 }) }}</option>
          </select>
        </div>
      </div>
    </section>

    <section class="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm shadow-slate-200/60 sm:p-6">
      <form @submit.prevent="run()">
        <label for="arthas-command" class="text-sm font-semibold text-slate-800">{{ t("commandLab.commandLabel") }}</label>
        <div class="mt-3 flex flex-col gap-3 lg:flex-row">
          <div class="flex min-w-0 flex-1 items-center rounded-xl border border-slate-300 bg-slate-900 px-4 focus-within:border-sky-500 focus-within:ring-2 focus-within:ring-sky-100">
            <span class="mr-2 select-none font-mono text-sm text-sky-400">$</span>
            <input id="arthas-command" v-model="command" class="h-12 min-w-0 flex-1 bg-transparent font-mono text-sm text-slate-100 outline-none placeholder:text-slate-400" :placeholder="t('commandLab.placeholder')" autocomplete="off" spellcheck="false" />
          </div>
          <button type="submit" class="inline-flex h-12 shrink-0 items-center justify-center gap-2 rounded-xl bg-sky-600 px-6 text-sm font-semibold text-white transition hover:bg-sky-700 disabled:cursor-wait disabled:opacity-70" :disabled="running || !command.trim()">
            <PlayIcon class="h-4 w-4" />
            {{ running ? t("commandLab.running") : t("commandLab.run") }}
          </button>
        </div>
        <p class="mt-2 text-xs leading-5 text-slate-600">{{ t("commandLab.help", { seconds: timeoutSeconds }) }}</p>
      </form>

      <div class="mt-5 flex flex-wrap gap-2">
        <button v-for="preset in presets" :key="preset.command" type="button" class="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-left transition hover:border-sky-200 hover:bg-sky-50 disabled:opacity-60" :disabled="running" :title="preset.hint" @click="run(preset.command)">
          <span class="block text-xs font-semibold text-slate-700">{{ preset.label }}</span>
          <code class="mt-0.5 block text-[11px] text-slate-600">{{ preset.command }}</code>
        </button>
      </div>

      <div v-if="history.length" class="mt-5 border-t border-slate-100 pt-4">
        <div class="mb-2 flex items-center justify-between">
          <p class="text-xs font-semibold text-slate-600">{{ t("commandLab.recent") }}</p>
          <button type="button" class="inline-flex items-center gap-1 text-xs text-slate-600 hover:text-rose-600" @click="clearHistory">
            <TrashIcon class="h-3.5 w-3.5" />
            {{ t("commandLab.clear") }}
          </button>
        </div>
        <div class="flex flex-wrap gap-2">
          <button v-for="item in history" :key="item" type="button" class="max-w-full truncate rounded-lg bg-slate-100 px-2.5 py-1.5 font-mono text-xs text-slate-600 hover:bg-slate-200 disabled:opacity-60" :disabled="running" @click="run(item)">{{ item }}</button>
        </div>
      </div>
    </section>

    <section v-if="errorMessage" class="flex gap-3 rounded-2xl bg-rose-50 p-4 text-sm text-rose-900 ring-1 ring-rose-200">
      <ExclamationIcon class="mt-0.5 h-5 w-5 shrink-0" />
      <p>{{ errorMessage }}</p>
    </section>

    <section v-if="running" class="grid min-h-64 place-items-center rounded-2xl border border-slate-200 bg-white">
      <div class="text-center">
        <RefreshIcon class="mx-auto h-7 w-7 animate-spin text-sky-600" />
        <p class="mt-3 text-sm text-slate-600">{{ t("commandLab.runningTarget") }}</p>
      </div>
    </section>

    <template v-else-if="outcome">
      <section class="flex flex-col gap-4 rounded-2xl border p-4 sm:flex-row sm:items-center sm:justify-between" :class="outcome.ok ? 'border-emerald-200 bg-emerald-50' : 'border-amber-200 bg-amber-50'">
        <div class="flex items-start gap-3">
          <CheckCircleIcon v-if="outcome.ok" class="mt-0.5 h-5 w-5 shrink-0 text-emerald-600" />
          <ExclamationIcon v-else class="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
          <div>
            <p class="text-sm font-semibold" :class="outcome.ok ? 'text-emerald-900' : 'text-amber-900'">{{ outcome.ok ? t("commandLab.success") : t("commandLab.failure") }}</p>
            <p v-if="!outcome.ok && outcome.message" class="mt-1 text-sm text-amber-800">{{ outcome.message }}</p>
            <code class="mt-1 block text-xs text-slate-600">{{ outcome.command }} · {{ outcome.durationMs }} ms</code>
          </div>
        </div>
        <div class="flex flex-wrap items-center gap-2">
          <button type="button" class="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600" @click="rawMode = !rawMode">{{ rawMode ? t("commandLab.viewStructured") : t("commandLab.viewJson") }}</button>
          <button type="button" class="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-600" @click="copyResult">
            <ClipboardCopyIcon class="h-3.5 w-3.5" />
            {{ copied ? t("commandLab.copied") : t("commandLab.copy") }}
          </button>
        </div>
      </section>

      <section v-if="rawMode || !structuredView" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
        <div class="border-b border-slate-200 bg-slate-50 px-4 py-3 text-sm font-semibold text-slate-700">{{ t("commandLab.rawResponse") }}</div>
        <pre class="max-h-[60vh] overflow-auto p-5 text-xs leading-6 text-slate-700">{{ pretty(outcome.response) }}</pre>
      </section>

      <template v-else>
        <section v-if="primaryType === 'version'" class="rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
          <p class="text-xs font-semibold uppercase tracking-[0.12em] text-slate-600">{{ t("commandLab.arthasVersion") }}</p>
          <p class="mt-3 text-4xl font-bold text-slate-900">{{ display(primaryResult?.version) }}</p>
        </section>

        <section v-else-if="jvmGroups.length" class="space-y-4">
          <div class="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <h2 class="text-xl font-semibold text-slate-900">{{ t("commandLab.jvmInfo") }}</h2>
            <input v-model="outputFilter" class="h-10 rounded-xl border border-slate-300 px-3 text-sm outline-none focus:border-sky-500 focus:ring-2 focus:ring-sky-100" :placeholder="t('commandLab.filterField')" />
          </div>
          <div v-for="[group, items] in jvmGroups" :key="group" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
            <div class="border-b border-slate-200 bg-slate-50 px-4 py-3 font-mono text-xs font-semibold text-slate-600">{{ group }}</div>
            <dl class="divide-y divide-slate-100">
              <template v-for="item in items" :key="`${group}-${item.name}`">
                <div v-if="matchesFilter(group, item.name, item.value)" class="grid gap-1 px-4 py-3 sm:grid-cols-[260px_1fr] sm:gap-6">
                  <dt class="break-all font-mono text-xs font-medium text-slate-600">{{ item.name }}</dt>
                  <dd class="min-w-0 break-words text-sm text-slate-800">{{ display(item.value) }}</dd>
                </div>
              </template>
            </dl>
          </div>
        </section>

        <section v-else-if="busyThreads.length" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div class="border-b border-slate-200 px-5 py-4">
            <h2 class="text-lg font-semibold text-slate-900">{{ t("commandLab.threadResults") }}</h2>
            <p class="mt-1 text-sm text-slate-600">{{ t("commandLab.threadCount", { count: busyThreads.length }) }}</p>
          </div>
          <div class="divide-y divide-slate-100">
            <details v-for="thread in busyThreads" :key="`${thread.id}-${thread.name}`">
              <summary class="flex cursor-pointer list-none items-center gap-3 px-5 py-3 hover:bg-slate-50">
                <span class="grid h-8 w-8 shrink-0 place-items-center rounded-lg bg-slate-100 text-xs font-semibold text-slate-700">#{{ thread.id }}</span>
                <span class="min-w-0 flex-1 truncate text-sm font-medium text-slate-800">{{ thread.name }}</span>
                <span class="rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">{{ thread.state }}</span>
                <span class="rounded-full bg-sky-50 px-2 py-0.5 text-xs font-semibold text-sky-700">{{ thread.cpu }}</span>
              </summary>
              <pre v-if="thread.stack" class="overflow-auto border-t border-slate-100 bg-slate-900 p-4 text-xs leading-6 text-slate-100">{{ thread.stack }}</pre>
            </details>
          </div>
        </section>

        <section v-else-if="propertyRows.length || ['sysprop', 'sysenv'].includes(primaryType)" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div class="flex flex-col gap-3 border-b border-slate-200 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 class="text-lg font-semibold text-slate-900">{{ primaryType === "sysprop" ? t("commandLab.systemProperties") : t("commandLab.environmentVariables") }}</h2>
              <p class="mt-1 text-sm text-slate-600">{{ t("commandLab.itemCount", { count: propertyRows.length }) }}</p>
            </div>
            <input v-model="outputFilter" class="h-10 rounded-xl border border-slate-300 px-3 text-sm outline-none focus:border-sky-500 focus:ring-2 focus:ring-sky-100" :placeholder="t('commandLab.filterNameValue')" />
          </div>
          <div class="max-h-[60vh] divide-y divide-slate-100 overflow-auto">
            <div v-for="row in propertyRows" :key="row.key" class="grid gap-1 px-5 py-3 text-sm sm:grid-cols-[280px_1fr] sm:gap-6">
              <span class="break-all font-mono text-xs font-medium text-slate-600">{{ row.key }}</span>
              <span class="break-words text-slate-800">{{ row.value }}</span>
            </div>
          </div>
        </section>

        <section v-else-if="jadResult" class="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div class="border-b border-slate-200 px-5 py-4">
            <h2 class="text-lg font-semibold text-slate-900">{{ t("commandLab.decompileResult") }}</h2>
            <p class="mt-1 break-all font-mono text-xs text-slate-600">{{ jadResult.location || jadResult.classInfo?.name }}</p>
          </div>
          <pre class="max-h-[65vh] overflow-auto bg-slate-900 p-5 text-xs leading-6 text-slate-100"><code>{{ jadResult.source }}</code></pre>
        </section>
      </template>
    </template>

    <section v-else class="grid min-h-64 place-items-center rounded-2xl border border-dashed border-slate-300 bg-white/60 p-8 text-center">
      <div class="max-w-md">
        <div class="mx-auto grid h-12 w-12 place-items-center rounded-2xl bg-slate-100 text-slate-500">
          <CodeIcon class="h-6 w-6" />
        </div>
        <h2 class="mt-4 text-lg font-semibold text-slate-800">{{ t("commandLab.emptyTitle") }}</h2>
        <p class="mt-2 text-sm leading-6 text-slate-600">{{ t("commandLab.emptyDescription") }}</p>
      </div>
    </section>
  </div>
</template>
