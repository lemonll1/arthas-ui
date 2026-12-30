<script setup lang="ts">
import {
  AcademicCapIcon,
  ArrowRightIcon,
  BeakerIcon,
  BookOpenIcon,
  ChartBarIcon,
  ChipIcon,
  CodeIcon,
  ExclamationIcon,
  PlayIcon,
  RefreshIcon,
  ShieldCheckIcon,
  TerminalIcon,
} from "@heroicons/vue/outline";
import { computed, onMounted, reactive, ref } from "vue";
import { RouterLink } from "vue-router";
import { locale, t } from "@/i18n";
import { executeCommand, type ArthasResult } from "@/services/arthasApi";

type JvmItem = {
  name: string;
  value: any;
  desc?: string;
};

type JvmInfo = Record<string, JvmItem[]>;

type BusyThread = {
  id: number;
  name: string;
  state: string;
  cpu: number;
  time?: number;
  daemon?: boolean;
};

const quickTasks = computed(() => [
  {
    title: t("home.tasks.overview.title"),
    description: t("home.tasks.overview.description"),
    command: "dashboard",
    to: "/dashboard",
    icon: ChartBarIcon,
    accent: "bg-sky-50 text-sky-700",
  },
  {
    title: t("home.tasks.threads.title"),
    description: t("home.tasks.threads.description"),
    command: "thread -n 5",
    to: "/synchronize/thread",
    icon: ChipIcon,
    accent: "bg-violet-50 text-violet-700",
  },
  {
    title: t("home.tasks.watch.title"),
    description: t("home.tasks.watch.description"),
    command: "watch",
    to: "/asynchronize/watch",
    icon: BeakerIcon,
    accent: "bg-emerald-50 text-emerald-700",
  },
  {
    title: t("home.tasks.trace.title"),
    description: t("home.tasks.trace.description"),
    command: "trace",
    to: "/asynchronize/trace",
    icon: PlayIcon,
    accent: "bg-amber-50 text-amber-700",
  },
  {
    title: t("home.tasks.jad.title"),
    description: t("home.tasks.jad.description"),
    command: "jad",
    to: "/synchronize/jad",
    icon: CodeIcon,
    accent: "bg-rose-50 text-rose-700",
  },
  {
    title: t("home.tasks.lab.title"),
    description: t("home.tasks.lab.description"),
    command: "command lab",
    to: "/console",
    icon: TerminalIcon,
    accent: "bg-slate-100 text-slate-700",
  },
]);

const snapshot = reactive({
  version: "",
  vmName: "",
  vmVersion: "",
  os: "",
  processors: 0,
  heapUsed: 0,
  heapMax: 0,
  loadAverage: 0,
  threads: 0,
  deadlocks: 0,
  loadedClasses: 0,
});

const busyThreads = ref<BusyThread[]>([]);
const loading = ref(false);
const checkedAt = ref<Date | null>(null);
const errorMessage = ref("");
const warningMessage = ref("");
let checkGeneration = 0;

function toNumber(value: unknown, fallback = 0) {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}

function formatBytes(value: unknown) {
  const bytes = toNumber(value, -1);
  if (bytes < 0) return "—";
  if (bytes < 1024) return `${bytes} B`;
  const units = ["KB", "MB", "GB", "TB"];
  let size = bytes / 1024;
  let unitIndex = 0;
  while (size >= 1024 && unitIndex < units.length - 1) {
    size /= 1024;
    unitIndex += 1;
  }
  return `${size >= 100 ? size.toFixed(0) : size.toFixed(1)} ${units[unitIndex]}`;
}

function getJvmValue(info: JvmInfo, group: string, name: string) {
  return info[group]?.find((item) => item.name === name)?.value;
}

function setJvmResult(result?: ArthasResult) {
  if (!result) return;
  const info = (result.jvmInfo || {}) as JvmInfo;
  const heap = (getJvmValue(info, "MEMORY", "HEAP-MEMORY-USAGE") || {}) as Record<
    string,
    unknown
  >;
  const heapUsed = toNumber(heap.used);
  const configuredMax = toNumber(heap.max);
  const committed = toNumber(heap.committed);

  snapshot.vmName = String(getJvmValue(info, "RUNTIME", "VM-NAME") || "—");
  snapshot.vmVersion = String(
    getJvmValue(info, "RUNTIME", "VM-VERSION") || "—",
  );
  snapshot.os = String(
    getJvmValue(info, "OPERATING-SYSTEM", "OS") || "—",
  );
  snapshot.processors = toNumber(
    getJvmValue(info, "OPERATING-SYSTEM", "PROCESSORS-COUNT"),
  );
  snapshot.loadAverage = toNumber(
    getJvmValue(info, "OPERATING-SYSTEM", "LOAD-AVERAGE"),
  );
  snapshot.heapUsed = heapUsed;
  snapshot.heapMax = configuredMax > 0 ? configuredMax : committed;
  snapshot.threads = toNumber(getJvmValue(info, "THREAD", "COUNT"));
  snapshot.deadlocks = toNumber(getJvmValue(info, "THREAD", "DEADLOCK-COUNT"));
  snapshot.loadedClasses = toNumber(
    getJvmValue(info, "CLASS-LOADING", "LOADED-CLASS-COUNT"),
  );
}

function resetSnapshot() {
  Object.assign(snapshot, {
    version: "",
    vmName: "",
    vmVersion: "",
    os: "",
    processors: 0,
    heapUsed: 0,
    heapMax: 0,
    loadAverage: 0,
    threads: 0,
    deadlocks: 0,
    loadedClasses: 0,
  });
  busyThreads.value = [];
}

async function runCheck() {
  const generation = ++checkGeneration;
  loading.value = true;
  errorMessage.value = "";
  warningMessage.value = "";
  resetSnapshot();

  try {
    const [versionOutcome, jvmOutcome, threadOutcome] = await Promise.all([
      executeCommand("version", { execTimeout: 10000 }),
      executeCommand("jvm", { execTimeout: 15000 }),
      executeCommand("thread -n 5", { execTimeout: 20000 }),
    ]);

    if (generation !== checkGeneration) return;

    const outcomes = [versionOutcome, jvmOutcome, threadOutcome];
    const failed = outcomes.filter((outcome) => !outcome.ok);
    if (failed.length === outcomes.length) {
      throw new Error(failed[0].message || t("home.quickCheckFailed"));
    }

    const versionResult = versionOutcome.results.find(
      (result) => result.type === "version",
    );
    const jvmResult = jvmOutcome.results.find((result) => result.type === "jvm");
    const threadResult = threadOutcome.results.find(
      (result) => result.type === "thread",
    );

    if (versionResult?.version) {
      snapshot.version = String(versionResult.version);
    }
    setJvmResult(jvmResult);
    if (!snapshot.version) snapshot.version = snapshot.vmVersion || "—";

    if (threadResult && Array.isArray(threadResult.busyThreads)) {
      busyThreads.value = (threadResult.busyThreads as BusyThread[])
        .slice()
        .sort((left, right) => toNumber(right.cpu) - toNumber(left.cpu))
        .slice(0, 5);
    }

    if (failed.length > 0) {
      warningMessage.value = t("home.partialFailure", {
        details: failed
          .map((outcome) =>
            t("home.partialFailureItem", {
              command: outcome.command,
              message: outcome.message,
            }),
          )
          .join(locale.value === "zh" ? "；" : "; "),
      });
    }
    checkedAt.value = new Date();
  } catch (error) {
    if (generation !== checkGeneration) return;
    errorMessage.value = error instanceof Error ? error.message : String(error);
  } finally {
    if (generation === checkGeneration) loading.value = false;
  }
}

const heapUsage = computed(() => {
  if (snapshot.heapMax <= 0) return 0;
  return Math.min(100, (snapshot.heapUsed / snapshot.heapMax) * 100);
});

const maxBusyCpu = computed(() =>
  busyThreads.value.reduce(
    (highest, thread) => Math.max(highest, toNumber(thread.cpu)),
    0,
  ),
);

const health = computed(() => {
  if (snapshot.deadlocks > 0) {
    return {
      tone: "danger",
      title: t("home.health.deadlockTitle", { count: snapshot.deadlocks }),
      detail: t("home.health.deadlockDetail"),
      boxClass: "border-rose-200 bg-rose-50 text-rose-900",
      iconClass: "bg-rose-100 text-rose-700",
    };
  }
  if (snapshot.heapMax > 0 && heapUsage.value >= 85) {
    return {
      tone: "warning",
      title: t("home.health.heapTitle"),
      detail: t("home.health.heapDetail"),
      boxClass: "border-amber-200 bg-amber-50 text-amber-900",
      iconClass: "bg-amber-100 text-amber-700",
    };
  }
  if (maxBusyCpu.value >= 80) {
    return {
      tone: "warning",
      title: t("home.health.cpuTitle"),
      detail: t("home.health.cpuDetail"),
      boxClass: "border-amber-200 bg-amber-50 text-amber-900",
      iconClass: "bg-amber-100 text-amber-700",
    };
  }
  return {
    tone: "healthy",
    title: t("home.health.okTitle"),
    detail: t("home.health.okDetail"),
    boxClass: "border-emerald-200 bg-emerald-50 text-emerald-900",
    iconClass: "bg-emerald-100 text-emerald-700",
  };
});

const checkedAtLabel = computed(() => {
  if (!checkedAt.value) return t("home.notChecked");
  return checkedAt.value.toLocaleTimeString(locale.value === "zh" ? "zh-CN" : "en-US", {
    hour12: false,
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
});

const learningSteps = computed(() => [
  {
    step: "01",
    title: t("home.learning.step1.title"),
    detail: t("home.learning.step1.detail"),
  },
  {
    step: "02",
    title: t("home.learning.step2.title"),
    detail: t("home.learning.step2.detail"),
  },
  {
    step: "03",
    title: t("home.learning.step3.title"),
    detail: t("home.learning.step3.detail"),
  },
]);

onMounted(runCheck);
</script>

<template>
  <div class="mx-auto max-w-[1440px] space-y-6 p-4 sm:p-6 lg:p-8">
    <section class="relative overflow-hidden rounded-3xl bg-slate-900 px-6 py-8 text-white shadow-xl shadow-slate-300/40 sm:px-8 lg:px-10 lg:py-10">
      <div class="absolute -right-16 -top-24 h-72 w-72 rounded-full bg-sky-500/20 blur-3xl"></div>
      <div class="absolute -bottom-28 left-1/3 h-64 w-64 rounded-full bg-indigo-500/20 blur-3xl"></div>
      <div class="relative flex flex-col gap-8 lg:flex-row lg:items-end lg:justify-between">
        <div class="max-w-3xl">
          <div class="mb-4 inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-medium text-sky-100 ring-1 ring-white/20">
            <AcademicCapIcon class="h-4 w-4" />
            {{ t("home.badge") }}
          </div>
          <h1 class="text-3xl font-bold sm:text-4xl">{{ t("home.title") }}</h1>
          <p class="mt-4 max-w-2xl text-sm leading-6 text-slate-100 sm:text-base">
            {{ t("home.description") }}
          </p>
        </div>
        <div class="flex shrink-0 items-center gap-3">
          <div class="text-right">
            <p class="text-xs font-medium text-slate-300">{{ t("home.lastCheck") }}</p>
            <p class="mt-1 text-sm font-medium text-white">{{ checkedAtLabel }}</p>
          </div>
          <button
            type="button"
            class="inline-flex items-center gap-2 rounded-xl bg-white px-4 py-2.5 text-sm font-semibold text-slate-900 transition hover:bg-sky-50 disabled:cursor-wait disabled:opacity-70"
            :disabled="loading"
            @click="runCheck"
          >
            <RefreshIcon class="h-4 w-4" :class="{ 'animate-spin': loading }" />
            {{ loading ? t("home.checking") : t("home.recheck") }}
          </button>
        </div>
      </div>
    </section>

    <section
      v-if="errorMessage"
      class="flex flex-col gap-4 rounded-2xl border border-rose-200 bg-rose-50 p-5 text-rose-900 sm:flex-row sm:items-center sm:justify-between"
    >
      <div class="flex items-start gap-3">
        <ExclamationIcon class="mt-0.5 h-5 w-5 shrink-0" />
        <div>
          <p class="font-semibold">{{ t("home.connectionFailed") }}</p>
          <p class="mt-1 text-sm text-rose-700">{{ errorMessage }}</p>
          <p class="mt-2 text-xs text-rose-600">{{ t("home.connectionHint") }}</p>
        </div>
      </div>
      <button class="btn btn-sm border-0 bg-rose-700 text-white hover:bg-rose-800" @click="runCheck">{{ t("common.retry") }}</button>
    </section>

    <template v-else>
      <section class="grid gap-4 md:grid-cols-2 xl:grid-cols-4">
        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50">
          <div class="flex items-center justify-between">
            <p class="text-[13px] font-semibold text-slate-600">{{ t("home.targetJvm") }}</p>
            <span class="h-2 w-2 rounded-full" :class="loading ? 'animate-pulse bg-amber-400' : checkedAt ? 'bg-emerald-500' : 'bg-slate-300'"></span>
          </div>
          <p class="mt-3 truncate text-2xl font-bold text-slate-900" :title="snapshot.vmName">{{ snapshot.vmName || t("home.connecting") }}</p>
          <p class="mt-2 truncate text-sm text-slate-600">{{ snapshot.vmVersion || t("home.waitingJvm") }} · {{ t("home.cores", { count: snapshot.processors || "—" }) }}</p>
        </article>

        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50">
          <div class="flex items-center justify-between">
            <p class="text-[13px] font-semibold text-slate-600">{{ t("home.heap") }}</p>
            <span class="text-xs font-semibold text-slate-700">{{ snapshot.heapMax > 0 ? `${heapUsage.toFixed(1)}%` : "—" }}</span>
          </div>
          <p class="mt-3 text-2xl font-semibold tracking-tight text-slate-900">{{ formatBytes(snapshot.heapUsed) }}</p>
          <div class="mt-3 h-1.5 overflow-hidden rounded-full bg-slate-100">
            <div
              class="h-full rounded-full transition-all"
              :class="heapUsage >= 85 ? 'bg-rose-500' : heapUsage >= 70 ? 'bg-amber-500' : 'bg-sky-500'"
              :style="{ width: `${heapUsage}%` }"
            ></div>
          </div>
          <p class="mt-2 text-sm text-slate-600">{{ t("home.heapLimit", { size: formatBytes(snapshot.heapMax) }) }}</p>
        </article>

        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50">
          <p class="text-[13px] font-semibold text-slate-600">{{ t("home.jvmThreads") }}</p>
          <p class="mt-3 text-2xl font-semibold tracking-tight text-slate-900">{{ snapshot.threads || "—" }}</p>
          <p class="mt-2 truncate text-sm text-slate-600">{{ t("home.busiestCpu", { cpu: maxBusyCpu.toFixed(1) }) }}</p>
        </article>

        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50">
          <p class="text-[13px] font-semibold text-slate-600">{{ t("home.locks") }}</p>
          <p class="mt-3 text-2xl font-semibold tracking-tight" :class="snapshot.deadlocks > 0 ? 'text-rose-600' : 'text-slate-900'">
            {{ snapshot.deadlocks }} <span class="text-base font-medium text-slate-600">{{ t("home.deadlocks") }}</span>
          </p>
          <p class="mt-2 truncate text-sm text-slate-600">{{ t("home.classesLoaded", { count: snapshot.loadedClasses || "—" }) }}</p>
        </article>
      </section>

      <section v-if="checkedAt" class="grid gap-4 xl:grid-cols-[1.15fr_0.85fr]">
        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50 sm:p-6">
          <div class="flex items-start justify-between gap-4">
            <div>
              <p class="text-xs font-semibold uppercase tracking-[0.12em] text-slate-500">{{ t("home.quickCheck") }}</p>
              <h2 class="mt-1 text-xl font-semibold text-slate-900">{{ t("home.summaryTitle") }}</h2>
            </div>
            <ShieldCheckIcon class="h-6 w-6 text-slate-300" />
          </div>
          <div class="mt-5 flex gap-4 rounded-2xl border p-4" :class="health.boxClass">
            <div class="grid h-10 w-10 shrink-0 place-items-center rounded-xl" :class="health.iconClass">
              <ShieldCheckIcon v-if="health.tone === 'healthy'" class="h-5 w-5" />
              <ExclamationIcon v-else class="h-5 w-5" />
            </div>
            <div>
              <p class="font-semibold">{{ health.title }}</p>
              <p class="mt-1 text-sm leading-6 text-slate-700">{{ health.detail }}</p>
            </div>
          </div>
          <dl class="mt-5 grid gap-x-8 gap-y-3 text-sm sm:grid-cols-2">
            <div class="flex justify-between gap-4 border-b border-slate-100 pb-3">
              <dt class="text-slate-600">{{ t("home.arthasVersion") }}</dt>
              <dd class="font-medium text-slate-800">{{ snapshot.version || "—" }}</dd>
            </div>
            <div class="flex justify-between gap-4 border-b border-slate-100 pb-3">
              <dt class="text-slate-600">{{ t("home.os") }}</dt>
              <dd class="truncate font-medium text-slate-800" :title="snapshot.os">{{ snapshot.os || "—" }}</dd>
            </div>
            <div class="flex justify-between gap-4 border-b border-slate-100 pb-3">
              <dt class="text-slate-600">{{ t("home.loadAverage") }}</dt>
              <dd class="font-medium text-slate-800">{{ snapshot.loadAverage.toFixed(2) }}</dd>
            </div>
            <div class="flex justify-between gap-4 border-b border-slate-100 pb-3">
              <dt class="text-slate-600">{{ t("home.checkTime") }}</dt>
              <dd class="font-medium text-slate-800">{{ checkedAtLabel }}</dd>
            </div>
          </dl>
          <p v-if="warningMessage" class="mt-4 rounded-xl bg-amber-50 px-4 py-3 text-sm text-amber-900 ring-1 ring-amber-200">{{ warningMessage }}</p>
        </article>

        <article class="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/50 sm:p-6">
          <div class="flex items-center justify-between gap-4">
            <div>
              <p class="text-xs font-semibold uppercase tracking-[0.12em] text-slate-500">{{ t("home.topThreads") }}</p>
              <h2 class="mt-1 text-xl font-semibold text-slate-900">{{ t("home.busyThreads") }}</h2>
            </div>
            <RouterLink class="text-sm font-medium text-sky-700 hover:text-sky-900" to="/synchronize/thread">{{ t("home.fullAnalysis") }}</RouterLink>
          </div>
          <div v-if="busyThreads.length > 0" class="mt-4 divide-y divide-slate-100">
            <div v-for="thread in busyThreads" :key="thread.id" class="flex items-center gap-3 py-3">
              <span class="grid h-8 w-8 shrink-0 place-items-center rounded-lg bg-slate-100 text-xs font-semibold text-slate-700">#{{ thread.id }}</span>
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-medium text-slate-800" :title="thread.name">{{ thread.name }}</p>
                <p class="mt-0.5 text-xs font-medium text-slate-600">{{ thread.state }}</p>
              </div>
              <span class="rounded-full bg-sky-50 px-2.5 py-1 text-xs font-semibold text-sky-700">{{ toNumber(thread.cpu).toFixed(1) }}%</span>
            </div>
          </div>
          <p v-else class="mt-8 rounded-xl bg-slate-50 p-4 text-sm text-slate-600">{{ t("home.noBusyThreads") }}</p>
        </article>
      </section>

      <section v-else-if="loading" class="grid gap-4 xl:grid-cols-2">
        <div class="h-64 animate-pulse rounded-2xl bg-white shadow-sm ring-1 ring-slate-200"></div>
        <div class="h-64 animate-pulse rounded-2xl bg-white shadow-sm ring-1 ring-slate-200"></div>
      </section>
    </template>

    <section>
      <div class="mb-4 flex items-end justify-between gap-4">
        <div>
          <p class="text-xs font-semibold uppercase tracking-[0.12em] text-slate-500">{{ t("home.chooseTask") }}</p>
          <h2 class="mt-1 text-2xl font-bold text-slate-900">{{ t("home.chooseTaskTitle") }}</h2>
        </div>
        <span class="hidden text-sm text-slate-600 sm:block">{{ t("home.chooseTaskHint") }}</span>
      </div>
      <div class="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        <RouterLink
          v-for="task in quickTasks"
          :key="task.to"
          :to="task.to"
          class="group rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm shadow-slate-200/40 transition duration-200 hover:-translate-y-0.5 hover:border-sky-200 hover:shadow-lg hover:shadow-slate-200/70"
        >
          <div class="flex items-start justify-between gap-4">
            <span class="grid h-11 w-11 place-items-center rounded-xl" :class="task.accent">
              <component :is="task.icon" class="h-5 w-5" />
            </span>
            <ArrowRightIcon class="h-5 w-5 text-slate-300 transition group-hover:translate-x-0.5 group-hover:text-sky-600" />
          </div>
          <h3 class="mt-5 text-base font-semibold text-slate-900">{{ task.title }}</h3>
          <p class="mt-2 min-h-[48px] text-sm leading-6 text-slate-600">{{ task.description }}</p>
          <code class="mt-4 inline-block rounded-lg bg-slate-900 px-2.5 py-1 text-xs font-medium text-slate-100">{{ task.command }}</code>
        </RouterLink>
      </div>
    </section>

    <section class="grid gap-6 rounded-3xl border border-slate-200/80 bg-white p-6 shadow-sm shadow-slate-200/50 lg:grid-cols-[0.72fr_1.28fr] lg:p-8">
      <div>
        <div class="grid h-12 w-12 place-items-center rounded-2xl bg-slate-900 text-white">
          <BookOpenIcon class="h-6 w-6" />
        </div>
        <h2 class="mt-5 text-2xl font-bold text-slate-900">{{ t("home.learning.title") }}</h2>
        <p class="mt-3 text-sm leading-6 text-slate-600">{{ t("home.learning.description") }}</p>
        <RouterLink class="mt-5 inline-flex items-center gap-2 text-sm font-semibold text-sky-700 hover:text-sky-900" to="/console">
          {{ t("home.learning.openLab") }}
          <ArrowRightIcon class="h-4 w-4" />
        </RouterLink>
      </div>
      <ol class="grid gap-3">
        <li v-for="item in learningSteps" :key="item.step" class="flex gap-4 rounded-2xl bg-slate-50 p-4">
          <span class="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-white text-sm font-semibold text-slate-700 shadow-sm">{{ item.step }}</span>
          <div>
            <p class="font-semibold text-slate-900">{{ item.title }}</p>
            <p class="mt-1 text-sm leading-6 text-slate-600">{{ item.detail }}</p>
          </div>
        </li>
      </ol>
    </section>
  </div>
</template>
