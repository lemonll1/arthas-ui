<script setup lang="ts">
import SelectCmd from '@/components/routeTo/SelectCmd.vue';
import { computed } from 'vue';
import { t } from '@/i18n';
// 初始化
const routes = computed<{ cmd: string, url: string }[]>(() => [
  {
    cmd: t("route.jvm.title"),
    url: "jvm"
  },{
    cmd: t("route.sysprop.title"),
    url:"sysprop"
  },{
    cmd: t("route.sysenv.title"),
    url:"sysenv"
  },{
    cmd: t("route.perCounter.title"),
    url:"PerCounter"
  },{
    cmd: t("route.vmoption.title"),
    url:"vmoption"
  },{
    cmd: t("route.options.title"),
    url:"options"
  }
])
</script>

<template>
  <div class="h-[90vh] overflow-auto flex">
  <SelectCmd :routes="routes"></SelectCmd>
    <div class="overflow-auto py-2 w-full flex flex-col flex-1 pointer-events-auto">
      <RouterView></RouterView>
    </div>
  </div>
</template>

<style scoped>

</style>
