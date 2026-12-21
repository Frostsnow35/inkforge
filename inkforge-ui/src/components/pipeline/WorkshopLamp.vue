<script setup lang="ts">
defineProps<{status:string; label:string; order:number}>()
</script>

<template>
  <span class="silk" :class="status.toLowerCase()"><span>{{ label }}</span></span>
</template>

<style scoped>
.silk{display:grid;justify-items:center;width:100%;aspect-ratio:224/434;position:relative;background:url('/silk.webp') center/contain no-repeat;filter:drop-shadow(3px 6px 5px #0b0b0d66)}
.silk::before,.silk::after{content:'';position:absolute;inset:0;opacity:0;transition:opacity .28s}
.silk::before{background:url('/silk-lit.webp') center/contain no-repeat}
.silk::after{background:radial-gradient(ellipse,#ffac455c 15%,#fe842528 40%,transparent 70%);inset:-20% -57% 0;z-index:-1}
.silk span{position:absolute;top:40%;transform:translateY(-50%);writing-mode:vertical-rl;font:bold clamp(22px,1.9vw,32px)/1 KaiTi,STKaiti,var(--serif);color:#382316;letter-spacing:.1em;text-shadow:0 1px 1px #fff2bb;white-space:nowrap}
.silk.done::before,.silk.done::after{opacity:1}
@media(max-width:1000px){.silk::after{inset:-16% -20% 0}}
@media(max-width:680px){.silk span{font-size:clamp(17px,4.8vw,22px)}}
</style>
