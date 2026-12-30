import { RouteRecordRaw } from "vue-router";

const routes: RouteRecordRaw[] = [
  {
    path: "/",
    redirect: "/home",
  },
  {
    path: "/home",
    meta: {
      titleKey: "route.home.title",
      descriptionKey: "route.home.description",
    },
    component: () => import("@/views/Home.vue"),
  },
  {
    path: "/config",
    component: () => import("@/views/Config.vue"),
    children:[
      {
        path:"",
        redirect:"/config/perCounter"
      },  {
        path: "perCounter",
        meta: { titleKey: "route.perCounter.title", descriptionKey: "route.perCounter.description" },
        component:()=>import("@/views/config/PerCounter.vue")
      },{
        path:"sysenv",
        meta: { titleKey: "route.sysenv.title", descriptionKey: "route.sysenv.description" },
        component:()=>import("@/views/config/Sysenv.vue")
      },{
        path:"sysprop",
        meta: { titleKey: "route.sysprop.title", descriptionKey: "route.sysprop.description" },
        component:()=>import("@/views/config/Sysprop.vue")
      },{
        path:"jvm",
        meta: { titleKey: "route.jvm.title", descriptionKey: "route.jvm.description" },
        component:()=>import("@/views/config/Jvm.vue")
      },{
        path:"vmoption",
        meta: { titleKey: "route.vmoption.title", descriptionKey: "route.vmoption.description" },
        component:()=>import("@/views/config/Vmoption.vue")
      },{
        path:"options",
        meta: { titleKey: "route.options.title", descriptionKey: "route.options.description" },
        component:()=>import("@/views/config/Options.vue")
      }
    ]
  },
  {
    path: "/dashboard",
    meta: { titleKey: "route.dashboard.title", descriptionKey: "route.dashboard.description" },
    component: () => import("@/views/DashBoard.vue"),
  },
  {
    path: "/synchronize",
    component: () => import("@/views/Synchronize.vue"),
    children: [
      {
        path: "",
        redirect: "/synchronize/mbean",
      },
      {
        path: "thread",
        meta: { titleKey: "route.thread.title", descriptionKey: "route.thread.description" },
        component: () => import("@/views/sync/Thread.vue"),
      },
      {
        path: "jad",
        meta: { titleKey: "route.jad.title", descriptionKey: "route.jad.description" },
        component: () => import("@/views/sync/Jad.vue"),
      },
      
      // {
      //   path: "retransform",
      //   component: () => import("@/views/sync/Retransform.vue"),
      // },
      {
        path: "mbean",
        meta: { titleKey: "route.mbean.title", descriptionKey: "route.mbean.description" },
        component: () => import("@/views/sync/Mbean.vue"),
      },
      {
        path: "classLoader",
        meta: { titleKey: "route.classLoader.title", descriptionKey: "route.classLoader.description" },
        component: () => import("@/views/sync/ClassLoader.vue"),
      },
      {
        path: "heapdump",
        meta: { titleKey: "route.heapdump.title", descriptionKey: "route.heapdump.description" },
        component: () => import("@/views/sync/HeapDump.vue"),
      },
      {
        path: "vmtool",
        meta: { titleKey: "route.vmtool.title", descriptionKey: "route.vmtool.description" },
        component: () => import("@/views/sync/Vmtool.vue"),
      },
      {
        path: "reset",
        meta: { titleKey: "route.reset.title", descriptionKey: "route.reset.description" },
        component: () => import("@/views/sync/Reset.vue"),
      },
      {
        path: "/synchronize/synchronize",
        redirect: "",
      },{
        path:"ognl",
        meta: { titleKey: "route.ognl.title", descriptionKey: "route.ognl.description" },
        component:()=>import("@/views/sync/Ognl.vue")
      },{
        path:"classInfo",
        meta: { titleKey: "route.classInfo.title", descriptionKey: "route.classInfo.description" },
        component:()=>import("@/views/sync/ClassInfo.vue")
      }
    ],
  },
  {
    path: "/asynchronize",
    component: () => import("@/views/Asynchronize.vue"),
    children: [
      {
        path: "",
        redirect: "/asynchronize/stack",
      },
      {
        path: "tt",
        meta: { titleKey: "route.tt.title", descriptionKey: "route.tt.description" },
        component: () => import("@/views/async/Tt.vue"),
      },
      {
        path: "ptofiler",
        meta: { titleKey: "route.profiler.title", descriptionKey: "route.profiler.description" },
        component: () => import("@/views/async/Profiler.vue"),
      },
      {
        path: "stack",
        meta: { titleKey: "route.stack.title", descriptionKey: "route.stack.description" },
        component: () => import("@/views/async/Stack.vue"),
      },
      {
        path: "monitor",
        meta: { titleKey: "route.monitor.title", descriptionKey: "route.monitor.description" },
        component: () => import("@/views/async/Monitor.vue"),
      },
      {
        path: "trace",
        meta: { titleKey: "route.trace.title", descriptionKey: "route.trace.description" },
        component: () => import("@/views/async/Trace.vue"),
      },
      {
        path: "watch",
        meta: { titleKey: "route.watch.title", descriptionKey: "route.watch.description" },
        component: () => import("@/views/async/Watch.vue"),
      },
      {
        path: "profiler",
        meta: { titleKey: "route.profiler.title", descriptionKey: "route.profiler.description" },
        component: ()=>import("@/views/async/Profiler.vue")
      }
    ],
  },{
    path:"/console",
    meta: { titleKey: "route.console.title", descriptionKey: "route.console.description" },
    component:()=>import("@/views/CommandLab.vue")
  }
];
export default routes;
