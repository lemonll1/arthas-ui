<script setup lang="ts">
import {
  CheckCircleIcon,
  ClipboardCopyIcon,
  ExclamationIcon,
} from "@heroicons/vue/outline";
import hljs from "highlight.js/lib/core";
import java from "highlight.js/lib/languages/java";
import { computed, ref } from "vue";
import { t } from "@/i18n";

hljs.registerLanguage("java", java);

const props = defineProps<{
  code: string;
}>();

const copyState = ref<"idle" | "copied" | "failed">("idle");
const highlightedCode = computed(() =>
  hljs.highlight(props.code, { language: "java" }).value,
);
const lineCount = computed(() =>
  props.code.replace(/\r\n?/g, "\n").split("\n").length,
);
const lineNumbers = computed(() =>
  Array.from({ length: lineCount.value }, (_, index) => index + 1).join("\n"),
);

async function copyCode() {
  try {
    await navigator.clipboard.writeText(props.code);
    copyState.value = "copied";
  } catch (_error) {
    copyState.value = "failed";
  }
  window.setTimeout(() => (copyState.value = "idle"), 1800);
}
</script>

<template>
  <section class="min-w-0 overflow-hidden rounded-xl border border-slate-800 bg-[#0b1220] shadow-xl shadow-slate-300/40">
    <header class="flex flex-wrap items-center justify-between gap-2 border-b border-white/10 bg-slate-900 px-3 py-2 sm:px-4">
      <div class="flex items-center gap-3 text-xs">
        <span class="rounded-md bg-sky-400/10 px-2 py-1 font-semibold tracking-wide text-sky-300 ring-1 ring-inset ring-sky-400/20">JAVA</span>
        <span class="text-slate-400">{{ t("source.lines", { count: lineCount }) }}</span>
      </div>
      <button
        type="button"
        class="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium text-slate-300 transition hover:bg-white/10 hover:text-white focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-400"
        :class="{ 'text-rose-300': copyState === 'failed' }"
        :disabled="copyState !== 'idle'"
        @click="copyCode"
      >
        <CheckCircleIcon v-if="copyState === 'copied'" class="h-4 w-4 text-emerald-400" />
        <ExclamationIcon v-else-if="copyState === 'failed'" class="h-4 w-4" />
        <ClipboardCopyIcon v-else class="h-4 w-4" />
        {{ copyState === "copied" ? t("source.copied") : copyState === "failed" ? t("source.copyFailed") : t("source.copy") }}
      </button>
    </header>

    <div class="max-h-[68vh] overflow-auto overscroll-contain bg-[#0b1220]" tabindex="0" :aria-label="t('source.code')">
      <div class="flex w-max min-w-full bg-[#0b1220]">
        <pre class="sticky left-0 z-10 shrink-0 select-none border-r border-white/10 bg-[#0b1220] px-3 py-4 text-right font-mono text-[13px] leading-6 text-slate-400" aria-hidden="true">{{ lineNumbers }}</pre>
        <pre class="min-w-0 flex-1 bg-[#0b1220] px-4 py-4 font-mono text-[13px] leading-6 text-slate-100"><code class="hljs java-source" v-html="highlightedCode"></code></pre>
      </div>
    </div>
  </section>
</template>

<style scoped>
.java-source {
  display: block;
  overflow: visible;
  padding: 0;
  color: #e2e8f0;
  background: #0b1220;
}

.java-source :deep(.hljs-comment),
.java-source :deep(.hljs-quote) {
  color: #94a3b8;
  font-style: italic;
}

.java-source :deep(.hljs-keyword),
.java-source :deep(.hljs-selector-tag),
.java-source :deep(.hljs-literal) {
  color: #7dd3fc;
}

.java-source :deep(.hljs-type),
.java-source :deep(.hljs-built_in),
.java-source :deep(.hljs-title.class_) {
  color: #93c5fd;
}

.java-source :deep(.hljs-title),
.java-source :deep(.hljs-title.function_) {
  color: #c4b5fd;
}

.java-source :deep(.hljs-string),
.java-source :deep(.hljs-regexp) {
  color: #86efac;
}

.java-source :deep(.hljs-number) {
  color: #fdba74;
}

.java-source :deep(.hljs-meta),
.java-source :deep(.hljs-meta .hljs-keyword) {
  color: #f9a8d4;
}

.java-source :deep(.hljs-variable),
.java-source :deep(.hljs-params) {
  color: #e2e8f0;
}
</style>
