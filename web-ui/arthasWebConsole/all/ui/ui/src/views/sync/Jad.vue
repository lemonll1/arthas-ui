<script setup lang="ts">
import ClassInput from '@/components/input/ClassInput.vue';
import { useMachine } from '@xstate/vue';
import machine from '@/machines/consoleMachine';
import { onBeforeMount, reactive, ref } from 'vue';
import { publicStore } from '@/stores/public';
import CmdResMenu from '@/components/show/CmdResMenu.vue';
import SourceCode from '@/components/show/SourceCode.vue';
const { getCommonResEffect } = publicStore()
const sourceM = useMachine(machine)
const code = ref('')
const locationMap = reactive(new Map<string, string[]>())
const getSource = (data: { classItem: Item; }) => {
  sourceM.send({
    type: "SUBMIT",
    value: {
      action: "exec",
      command: `jad ${data.classItem.value}`
    }
  })
}
getCommonResEffect(sourceM, body => {
  const result = body.results[0]

  if (result.type === "jad") {
    code.value = result.source
    locationMap.clear()

    locationMap.set('location', [result.location])
    Object.entries(result.classInfo).forEach(([k, v]) => {
      let value: string[] = []
      if (k === "classloader") value = v as string[]
      else value.push(v.toString())
      locationMap.set(k, value)
    })
  }
})
onBeforeMount(() => {
  sourceM.send("INIT")
})
</script>
<template>
  <div class="mx-auto max-w-[1440px] p-4 sm:p-6 lg:p-8">
    <div class="mb-4">
      <ClassInput :submit-f="getSource"></ClassInput>
    </div>
    <div v-if="code !== ''" class="min-w-0 space-y-4">
      <CmdResMenu title="classInfo" :map="locationMap" button-width="w-full sm:w-80"></CmdResMenu>
      <SourceCode :code="code" />
    </div>
  </div>
</template>
