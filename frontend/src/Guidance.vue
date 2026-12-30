<script setup lang="ts">
// 内容对应 SRS FR-09/UC-09、API #7 的证明类型与隐私提示。
// 证明指引为公开说明；后续如接入 GET /public/evidence-guidance，可由服务端配置替换而不改变页面结构。
const types = [
  '未公开特征描述',
  '外观描述',
  '物品照片',
  '购买记录',
  '序列号 / 独特标记',
  '使用痕迹或聊天记录',
]
const privacyNotes = [
  '不要求提供身份证号、完整学号或设备口令。',
  '只提交证明归属所必需的最少信息；公开描述中不要填写证件号码、联系方式等敏感内容。',
  '证明材料仅由获授权的审核人员查看，访问会逐次记录审计；如信息有误，请及时联系暂存点。',
]
</script>

<template>
  <section class="page">
    <span class="kicker">归属证明</span>
    <h1>如何证明这件物品是我的</h1>
    <div class="card">
      <h2>可以提供的证明类型</h2>
      <ul>
        <li v-for="type in types" :key="type">{{ type }}</li>
      </ul>
      <h2>隐私提示</h2>
      <ul>
        <li v-for="note in privacyNotes" :key="note">{{ note }}</li>
      </ul>
      <h2>证件类物品</h2>
      <p>可提供证件姓名、签发或有效期信息、挂失记录等；不要提交完整证件号码，也不要在公开描述中填写证件信息。</p>
      <p class="meta">以上为需求阶段的候选证明方式与隐私提示；具体审核结论由工作人员按归属证据作出，系统不会自动判定。</p>
      <div class="links">
        <RouterLink class="plain" to="/items">查看公开信息 →</RouterLink>
        <RouterLink class="plain" to="/login">登录后发布或办理 →</RouterLink>
      </div>
    </div>
  </section>
</template>
