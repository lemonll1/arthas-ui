<script setup lang="ts">
import { locale, setLocale, t, type Locale } from "@/i18n";

function select(value: Locale) {
  if (locale.value !== value) setLocale(value);
}
</script>

<template>
  <div
    class="inline-flex shrink-0 items-center rounded-lg border border-slate-200 bg-slate-100 p-0.5 text-xs font-medium"
    role="group"
    :aria-label="t('language.label')"
  >
    <button
      type="button"
      class="rounded-md px-2 py-1 transition"
      :class="locale === 'zh' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'"
      :aria-pressed="locale === 'zh'"
      :aria-label="t('language.switchToZh')"
      @click="select('zh')"
    >
      {{ t("language.zh") }}
    </button>
    <button
      type="button"
      class="rounded-md px-2 py-1 transition"
      :class="locale === 'en' ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'"
      :aria-pressed="locale === 'en'"
      :aria-label="t('language.switchToEn')"
      @click="select('en')"
    >
      {{ t("language.en") }}
    </button>
  </div>
</template>
