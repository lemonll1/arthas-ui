<script setup lang="ts">
import ErrDialog from "@/components/dialog/ErrDialog.vue";
import InputDialog from "@/components/dialog/InputDialog.vue";
import SuccessDialog from "@/components/dialog/SuccessDialog.vue";
import WarnDialog from "@/components/dialog/WarnDialog.vue";
import NavHeader from "@/components/NavHeader.vue";
import LanguageToggle from "@/components/LanguageToggle.vue";
import { fetchStore } from "@/stores/fetch";
import { publicStore } from "@/stores/public";
import { t } from "@/i18n";
import { computed, onBeforeUnmount, watch } from "vue";
import { useRoute } from "vue-router";

const fetchStoreInstance = fetchStore();
const publicStoreInstance = publicStore();
const route = useRoute();
const pageTitle = computed(() => {
  const key = route.meta.titleKey;
  return typeof key === "string" ? t(key) : t("app.defaultTitle");
});
const pageDescription = computed(() => {
  const key = route.meta.descriptionKey;
  return typeof key === "string" ? t(key) : t("app.defaultDescription");
});

watch(
  pageTitle,
  (title) => {
    document.title = `${title} · ${t("app.documentTitle")}`;
  },
  { immediate: true },
);

onBeforeUnmount(() => {
  fetchStoreInstance.interruptJob().catch(() => undefined);
});
</script>

<template>
  <div class="app-viewport flex overflow-hidden bg-slate-50 text-slate-900">
    <nav-header />
    <div class="flex min-h-0 min-w-0 flex-1 flex-col pt-16 lg:pt-0">
      <header class="hidden h-16 shrink-0 items-center justify-between border-b border-slate-200 bg-white px-6 lg:flex">
        <div class="min-w-0">
          <p class="truncate text-sm font-semibold text-slate-900">
            {{ pageTitle }}
          </p>
          <p class="truncate text-[13px] text-slate-600">
            {{ pageDescription }}
          </p>
        </div>
        <div class="flex items-center gap-3">
          <language-toggle />
          <div class="flex items-center gap-2 text-[13px] font-medium text-slate-600">
            <span class="h-1.5 w-1.5 rounded-full bg-emerald-500"></span>
            {{ t("app.localApi") }}
          </div>
        </div>
      </header>
      <main class="min-h-0 min-w-0 flex-1 overflow-auto">
        <router-view />
      </main>
    </div>
  </div>

  <err-dialog v-if="publicStoreInstance.isErr" />
  <success-dialog v-if="publicStoreInstance.isSuccess" />
  <input-dialog v-if="publicStoreInstance.isInput" />
  <warn-dialog v-if="publicStoreInstance.isWarn" />
</template>
