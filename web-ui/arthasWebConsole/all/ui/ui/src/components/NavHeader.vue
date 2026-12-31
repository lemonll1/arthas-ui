<script setup lang="ts">
import {
  AdjustmentsIcon,
  BeakerIcon,
  BookOpenIcon,
  ChartBarIcon,
  ChipIcon,
  CodeIcon,
  CogIcon,
  CollectionIcon,
  ExternalLinkIcon,
  LightningBoltIcon,
  LogoutIcon,
  MenuIcon,
  PlayIcon,
  RefreshIcon,
  ShieldCheckIcon,
  TerminalIcon,
  TrashIcon,
  XIcon,
} from "@heroicons/vue/outline";
import pic from "~/assert/arthas.png";
import LanguageToggle from "@/components/LanguageToggle.vue";
import { t } from "@/i18n";
import { executeCommand } from "@/services/arthasApi";
import { fetchStore } from "@/stores/fetch";
import { publicStore } from "@/stores/public";
import { computed, onMounted, ref, watch } from "vue";
import { RouterLink, useRoute } from "vue-router";

const route = useRoute();
const fetchS = fetchStore();
const publicS = publicStore();
const version = ref("N/A");
const mobileOpen = ref(false);
const stoppingMount = ref(false);
const mountStopped = ref(false);

const routePath = computed(() => route.path);
const versionLabel = computed(() =>
  version.value === "offline" ? t("common.offline") : version.value,
);

const navigation = computed(() => [
  {
    label: t("nav.learn"),
    items: [
      { name: t("nav.home"), to: "/home", icon: ShieldCheckIcon, hint: t("nav.homeHint") },
      { name: t("nav.dashboard"), to: "/dashboard", icon: ChartBarIcon, hint: t("nav.dashboardHint") },
      { name: t("nav.commandLab"), to: "/console", icon: TerminalIcon, hint: t("nav.commandLabHint") },
    ],
  },
  {
    label: t("nav.diagnostics"),
    items: [
      { name: t("nav.thread"), to: "/synchronize/thread", icon: ChipIcon, hint: t("nav.threadHint") },
      { name: t("nav.watch"), to: "/asynchronize/watch", icon: BeakerIcon, hint: t("nav.watchHint") },
      { name: t("nav.trace"), to: "/asynchronize/trace", icon: PlayIcon, hint: t("nav.traceHint") },
      { name: t("nav.jad"), to: "/synchronize/jad", icon: CodeIcon, hint: t("nav.jadHint") },
      { name: t("nav.classLoader"), to: "/synchronize/classLoader", icon: CollectionIcon, hint: t("nav.classLoaderHint") },
    ],
  },
  {
    label: t("nav.runtime"),
    items: [
      { name: t("nav.jvm"), to: "/config/jvm", icon: CogIcon, hint: t("nav.jvmHint") },
      { name: t("nav.sysprop"), to: "/config/sysprop", icon: BookOpenIcon, hint: t("nav.syspropHint") },
      { name: t("nav.options"), to: "/config/options", icon: AdjustmentsIcon, hint: t("nav.optionsHint") },
    ],
  },
]);

function isActive(path: string) {
  if (path === "/home") return routePath.value === "/home" || routePath.value === "/";
  if (path === "/config/jvm") {
    return routePath.value === "/config" || routePath.value.startsWith("/config/");
  }
  return routePath.value.startsWith(path);
}

async function refreshVersion() {
  try {
    const outcome = await executeCommand("version", { execTimeout: 10000 });
    const result = outcome.results.find((item) => item.type === "version");
    version.value = result?.version ? String(result.version) : "N/A";
  } catch (_error) {
    version.value = "offline";
  }
}

function interruptCurrentJob() {
  fetchS.interruptJob().catch(() => undefined);
}

async function connectSession() {
  try {
    await fetchS.initSession();
  } catch (_error) {
    // The global request state machine reports the failure.
  }
}

async function disconnectSession() {
  interruptCurrentJob();
  try {
    await fetchS.closeSession();
  } catch (_error) {
    // The global request state machine reports the failure.
  }
}

async function runMaintenance(command: string, successMessage: string) {
  try {
    const outcome = await executeCommand(command);
    if (!outcome.ok) throw new Error(outcome.message);
    publicS.$patch({ isSuccess: true, SuccessMessage: successMessage });
  } catch (error) {
    publicS.$patch({
      isErr: true,
      ErrMessage: error instanceof Error ? error.message : String(error),
    });
  }
}

function forceGc() {
  runMaintenance("vmtool --action forceGc", t("nav.gcSuccess"));
}

function resetClasses() {
  runMaintenance("reset", t("nav.resetSuccess"));
}

function shutdown() {
  if (stoppingMount.value || mountStopped.value) return;
  publicS.warnMessage = t("nav.stopConfirm");
  publicS.warningFn = async () => {
    stoppingMount.value = true;
    try {
      await executeCommand("stop", { execTimeout: 5000 });
    } catch (_error) {
      // Leaving this page after stop may close the HTTP connection.
    } finally {
      stoppingMount.value = false;
      mountStopped.value = true;
      mobileOpen.value = false;
      fetchS.$patch({ online: false, wait: false, jobRunning: false });
      publicS.$patch({
        isSuccess: true,
        SuccessMessage: t("nav.stopSuccess"),
      });
    }
  };
  publicS.isWarn = true;
}

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false;
  },
);

onMounted(refreshVersion);
</script>

<template>
  <div class="contents">
    <aside class="hidden h-full w-64 shrink-0 flex-col bg-slate-900 text-slate-100 shadow-xl shadow-slate-900/20 lg:flex">
      <div class="flex h-16 shrink-0 items-center gap-3 border-b border-white/10 px-5">
        <div class="grid h-9 w-9 place-items-center rounded-xl bg-white p-1.5">
          <img :src="pic" alt="Arthas" class="h-full w-full object-contain" />
        </div>
        <div class="min-w-0">
          <p class="truncate text-sm font-semibold text-white">Arthas UI</p>
          <p class="text-xs text-slate-300">{{ t("nav.brandSubtitle") }}</p>
        </div>
        <span class="ml-auto rounded-md bg-white/10 px-1.5 py-0.5 text-[11px] font-medium text-slate-200">v{{ versionLabel }}</span>
      </div>

      <nav class="min-h-0 flex-1 space-y-6 overflow-y-auto px-3 py-5">
        <div v-for="group in navigation" :key="group.label">
          <p class="px-3 text-xs font-semibold text-slate-400">
            {{ group.label }}
          </p>
          <div class="mt-2 space-y-1">
            <RouterLink
              v-for="item in group.items"
              :key="item.to"
              :to="item.to"
              class="group flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition"
              :class="isActive(item.to) ? 'bg-sky-700 text-white shadow-lg shadow-slate-900/40' : 'text-slate-200 hover:bg-white/10 hover:text-white'"
              :title="item.hint"
            >
              <component :is="item.icon" class="h-4 w-4 shrink-0" />
              <span class="min-w-0 flex-1 truncate">{{ item.name }}</span>
              <span v-if="fetchS.jobRunning && item.to === '/asynchronize/watch'" class="h-1.5 w-1.5 rounded-full bg-amber-300"></span>
            </RouterLink>
          </div>
        </div>

        <div>
          <p class="px-3 text-xs font-semibold text-slate-400">{{ t("nav.raw") }}</p>
          <div class="mt-2 space-y-1">
            <a href="/" target="_blank" class="flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium text-slate-200 transition hover:bg-white/10 hover:text-white">
              <TerminalIcon class="h-4 w-4" />
              {{ t("nav.terminal") }}
              <ExternalLinkIcon class="ml-auto h-3.5 w-3.5 text-slate-400" />
            </a>
            <a href="https://arthas.aliyun.com/doc/commands.html" target="_blank" rel="noreferrer" class="flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium text-slate-200 transition hover:bg-white/10 hover:text-white">
              <BookOpenIcon class="h-4 w-4" />
              {{ t("nav.docs") }}
              <ExternalLinkIcon class="ml-auto h-3.5 w-3.5 text-slate-400" />
            </a>
          </div>
        </div>
      </nav>

      <div class="shrink-0 space-y-3 border-t border-white/10 p-4">
        <div v-if="fetchS.jobRunning" class="rounded-xl bg-amber-400/10 p-3 ring-1 ring-amber-400/20">
          <p class="text-xs font-medium text-amber-200">{{ t("nav.running") }}</p>
          <button type="button" class="mt-2 w-full rounded-lg bg-amber-400 px-3 py-1.5 text-xs font-semibold text-slate-900 hover:bg-amber-300" @click="interruptCurrentJob">
            {{ t("nav.stopJob") }}
          </button>
        </div>

        <details class="group rounded-xl bg-white/5">
          <summary class="flex cursor-pointer list-none items-center justify-between px-3 py-2 text-xs font-medium text-slate-200">
            {{ t("nav.maintenance") }}
            <span class="text-slate-400 transition group-open:rotate-180">⌄</span>
          </summary>
          <div class="space-y-1 border-t border-white/10 p-2">
            <button type="button" class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left text-xs text-slate-200 hover:bg-white/10 hover:text-white" @click="forceGc">
              <LightningBoltIcon class="h-3.5 w-3.5" />
              {{ t("nav.forceGc") }}
            </button>
            <button type="button" class="flex w-full items-center gap-2 rounded-lg px-2 py-1.5 text-left text-xs text-slate-200 hover:bg-white/10 hover:text-white" @click="resetClasses">
              <RefreshIcon class="h-3.5 w-3.5" />
              {{ t("nav.resetInstrumentation") }}
            </button>
          </div>
        </details>

        <div class="flex items-center gap-2">
          <span class="h-2 w-2 rounded-full" :class="fetchS.online ? 'bg-emerald-400' : 'bg-slate-600'"></span>
          <span class="min-w-0 flex-1 truncate text-xs text-slate-300">{{ fetchS.online ? t("nav.sessionConnected") : t("nav.sessionTemporary") }}</span>
          <button v-if="fetchS.online" type="button" class="rounded-lg p-1.5 text-slate-300 hover:bg-white/10 hover:text-white" :title="t('nav.closeSession')" @click="disconnectSession">
            <LogoutIcon class="h-4 w-4" />
          </button>
          <button v-else type="button" class="rounded-lg px-2 py-1 text-[11px] text-sky-300 hover:bg-white/5" :title="t('nav.createSession')" @click="connectSession">{{ t("nav.connect") }}</button>
        </div>
        <button type="button" class="flex w-full items-center justify-center gap-2 rounded-lg border border-rose-400/20 bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-200 transition hover:bg-rose-500/20 disabled:cursor-wait disabled:opacity-60" :disabled="stoppingMount || mountStopped" @click="shutdown">
          <TrashIcon class="h-3.5 w-3.5" />
          {{ mountStopped ? t("nav.mountStopped") : stoppingMount ? t("nav.stoppingMount") : t("nav.stopMount") }}
        </button>
      </div>
    </aside>

    <header class="fixed inset-x-0 top-0 z-40 flex h-16 items-center justify-between border-b border-slate-200 bg-white px-4 lg:hidden">
      <RouterLink to="/home" class="flex items-center gap-2.5">
        <div class="grid h-8 w-8 place-items-center rounded-lg bg-slate-900 p-1">
          <img :src="pic" alt="Arthas" class="h-full w-full object-contain" />
        </div>
        <span class="text-sm font-semibold text-slate-900">Arthas UI</span>
      </RouterLink>
      <div class="flex items-center gap-2">
        <language-toggle />
        <button type="button" class="rounded-lg p-2 text-slate-600 hover:bg-slate-100" :aria-label="t('nav.openNavigation')" @click="mobileOpen = true">
          <MenuIcon class="h-5 w-5" />
        </button>
      </div>
    </header>

    <div v-if="mobileOpen" class="fixed inset-0 z-50 flex lg:hidden" role="dialog" aria-modal="true">
      <button type="button" class="absolute inset-0 bg-slate-900/70 backdrop-blur-sm" :aria-label="t('nav.closeNavigation')" @click="mobileOpen = false"></button>
      <aside class="relative flex h-full w-[86%] max-w-xs flex-col bg-slate-900 text-slate-100 shadow-2xl">
        <div class="flex h-16 items-center justify-between border-b border-white/10 px-4">
          <span class="text-sm font-semibold text-white">{{ t("nav.workspace") }}</span>
          <button type="button" class="rounded-lg p-2 text-slate-400 hover:bg-white/10 hover:text-white" :aria-label="t('nav.closeNavigation')" @click="mobileOpen = false">
            <XIcon class="h-5 w-5" />
          </button>
        </div>
        <nav class="min-h-0 flex-1 space-y-6 overflow-y-auto px-3 py-5">
          <div v-for="group in navigation" :key="`mobile-${group.label}`">
            <p class="px-3 text-xs font-semibold text-slate-400">{{ group.label }}</p>
            <div class="mt-2 space-y-1">
              <RouterLink
                v-for="item in group.items"
                :key="`mobile-${item.to}`"
                :to="item.to"
                class="flex items-center gap-3 rounded-xl px-3 py-3 text-sm font-medium"
                :class="isActive(item.to) ? 'bg-sky-700 text-white' : 'text-slate-200 hover:bg-white/10 hover:text-white'"
              >
                <component :is="item.icon" class="h-4 w-4" />
                <span class="flex-1">{{ item.name }}</span>
                <span class="text-[11px] text-slate-300">{{ item.hint }}</span>
              </RouterLink>
            </div>
          </div>
        </nav>
        <div class="shrink-0 space-y-3 border-t border-white/10 p-4">
          <div class="flex items-center gap-2 text-xs text-slate-300">
            <span class="h-2 w-2 rounded-full" :class="fetchS.online ? 'bg-emerald-400' : 'bg-slate-600'"></span>
            {{ fetchS.online ? t("nav.sessionConnected") : t("nav.sessionTemporary") }}
          </div>
          <button type="button" class="flex w-full items-center justify-center gap-2 rounded-lg border border-rose-400/20 bg-rose-500/10 px-3 py-2 text-xs font-semibold text-rose-200 disabled:cursor-wait disabled:opacity-60" :disabled="stoppingMount || mountStopped" @click="shutdown">
            <TrashIcon class="h-3.5 w-3.5" />
            {{ mountStopped ? t("nav.mountStopped") : stoppingMount ? t("nav.stoppingMount") : t("nav.stopMount") }}
          </button>
        </div>
      </aside>
    </div>
  </div>
</template>
