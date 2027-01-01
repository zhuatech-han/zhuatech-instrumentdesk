<script setup>
import { ref, computed, nextTick, onMounted } from "vue";
import QRCode from "qrcode";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import {
  titles,
  columns,
  labels,
  money,
  yuan,
  number,
  filters,
  name,
  show,
  fields,
  choices,
  types,
} from "./model";
import { download } from "./excel";
const self = location.pathname != "/admin.html",
  user = ref(),
  loading = ref(true),
  busy = ref(false),
  error = ref(""),
  issue = ref(""),
  message = ref(""),
  mobile = ref(false);
const creds = ref({ login: "", password: "" }),
  kind = ref(self ? "menu" : "orders"),
  date = ref(""),
  today = ref(""),
  menu = ref(),
  data = ref(),
  page = ref(1),
  draft = ref({}),
  query = ref({}),
  detail = ref(),
  dialog = ref(),
  form = ref({}),
  op = ref(""),
  target = ref({}),
  qr = ref();
const admin = computed(() => user.value?.kind === "admin");
const nav = computed(() =>
  admin.value
    ? [
        "orders",
        "menu",
        "devices",
        "projects",
        "pauses",
        "accounts",
        "policy",
        "ledger",
        "stats",
        "rank",
        "notices",
        "audit",
      ]
    : self
      ? ["menu", "orders", "ledger", "notices"]
      : ["orders", "stats", "notices"],
);
const title = computed(() =>
  kind.value === "menu" && !self ? "代客预约" : titles[kind.value],
);
const cols = computed(() =>
  kind.value === "stats" && query.value.period === "时段"
    ? ["title", "machine", "span", "orders", "checked", "utilization"]
    : columns[kind.value]?.split(" ") || [],
);
const hasDay = computed(() =>
  ["orders", "pauses", "stats", "rank", "ledger", "audit", "notices"].includes(
    kind.value,
  ),
);
const fieldList = computed(() => fields[op.value]?.split(" ") || []);
const editable = computed(() =>
  admin.value
    ? {
        devices: "保存设备",
        projects: "保存项目",
        pauses: "保存日历",
        policy: "保存规则",
        accounts: "修改档案",
      }[kind.value]
    : null,
);
const additions = {
  devices: "新增设备",
  projects: "新增项目",
  pauses: "新增日历",
  accounts: "新增账号",
};
const pick = ref({}),
  selected = ref([]),
  memberLogin = ref("");
const current = computed(() =>
  menu.value?.projects.find((p) => p.id === pick.value.project),
);
const chosen = computed(
  () =>
    menu.value?.slots.filter((s) => selected.value.includes(s.opening)) || [],
);
const sum = computed(() => chosen.value.reduce((v, s) => v + s.price, 0));
const due = computed(() =>
  current.value.charge === "定金"
    ? Math.min(current.value.deposit, sum.value)
    : sum.value,
);
function toggle(s) {
  selected.value = selected.value.includes(s)
    ? selected.value.filter((x) => x !== s)
    : [...selected.value, s];
}
function options(k) {
  if (k === "device")
    return Object.fromEntries(
      (menu.value?.devices || []).map((x) => [x.id, x.machine]),
    );
  return choices[k];
}
function dayPlus(day, n) {
  let x = new Date(day + "T00:00:00Z");
  x.setUTCDate(x.getUTCDate() + n);
  return x.toISOString().slice(0, 10);
}
const notice = ref(""),
  voice = ref(false);
let lastNotice = null;
setInterval(async () => {
  if (!user.value || self || document.hidden) return;
  try {
    const r = (await api("page?kind=notices")).rows[0];
    if (r && lastNotice != null && r.id > lastNotice) {
      notice.value = r.content;
      if (voice.value && window.speechSynthesis)
        window.speechSynthesis.speak(
          new SpeechSynthesisUtterance("有新的预约通知"),
        );
    }
    lastNotice = r?.id || 0;
  } catch {}
}, 30000);
let epoch = 0;
function signout() {
  notice.value = "";
  lastNotice = null;
  voice.value = false;
  epoch++;
  user.value = null;
  loading.value = false;
  dialog.value?.close();
  detail.value = null;
  form.value = {};
  data.value = null;
  menu.value = null;
  selected.value = [];
  pick.value = {};
  target.value = {};
  draft.value = {};
  query.value = {};
  mobile.value = false;
  memberLogin.value = "";
  message.value = "";
  error.value = "";
  issue.value = "";
  op.value = "";
  creds.value = { login: "", password: "" };
}
async function api(path, body) {
  const version = epoch;
  const r = await fetch("/api/" + path, {
    method: body ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-InstrumentDesk": "1",
      ...(user.value ? { "X-Account": user.value.login } : {}),
    },
    body: body ? JSON.stringify(body) : null,
  }).catch(() => {
    throw Error(body ? "未收到结果，请先核对记录" : "网络不可用");
  });
  const x = await r.json().catch(() => ({}));
  if (version !== epoch) throw Error("请求已过期");
  if (!r.ok) {
    if (r.status === 401 && user.value) signout();
    throw Error(
      x.message ||
        (r.status === 429 ? "请求频繁，请稍后重试" : "请求失败 " + r.status),
    );
  }
  return x;
}
async function session(login = false) {
  busy.value = true;
  error.value = "";
  try {
    if (login)
      await api("login", { ...creds.value, mode: self ? "customer" : "staff" });
    const x = await api("session");
    if ((x.user.kind === "customer") !== self) throw Error("请切换登录入口");
    user.value = x.user;
    today.value = x.today;
    date.value = x.today;
    creds.value.password = "";
    await go(nav.value[0]);
  } catch (e) {
    if (login || e.message !== "请重新登录") error.value = e.message;
  } finally {
    busy.value = false;
    loading.value = false;
  }
}
onMounted(() => session());
async function logout() {
  try {
    await api("logout", {});
    signout();
  } catch (e) {
    error.value = e.message;
  }
}
function go(k) {
  kind.value = k;
  if (k === "menu") {
    date.value = today.value;
    pick.value = {};
    memberLogin.value = "";
  }
  detail.value = null;
  mobile.value = false;
  message.value = "";
  window.scrollTo(0, 0);
  return reset();
}
function reset() {
  draft.value = ["stats", "rank"].includes(kind.value)
    ? { period: kind.value === "stats" ? "日" : "月", day: today.value }
    : {};
  return search();
}
function search() {
  message.value = "";
  query.value = Object.fromEntries(
    Object.entries(draft.value).filter(([, v]) => v != null),
  );
  return load(1);
}
function url() {
  return (
    "page?" +
    new URLSearchParams({ ...query.value, kind: kind.value, page: page.value })
  );
}
async function load(pg = page.value) {
  const version = ++epoch;
  loading.value = true;
  error.value = "";
  page.value = pg;
  try {
    if (kind.value === "menu") {
      if (!date.value) date.value = today.value;
      const x = await api(
        "menu?" + new URLSearchParams({ ...pick.value, day: date.value }),
      );
      menu.value = x;
      today.value = x.today;
      pick.value.project = x.project || 0;
      selected.value = [];
    } else {
      if (admin.value && ["projects", "pauses"].includes(kind.value))
        menu.value = await api("menu?day=" + today.value);
      const x = await api(url());
      data.value = x;
      page.value = x.page;
    }
  } catch (e) {
    if (version === epoch) {
      error.value = e.message;
      if (kind.value === "menu") {
        pick.value = {};
        memberLogin.value = "";
        date.value = today.value;
      }
    }
  } finally {
    if (version === epoch) loading.value = false;
  }
}
async function exportFile() {
  busy.value = true;
  try {
    download(kind.value, title.value, await api(url() + "&export=true"));
  } catch (e) {
    message.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function view(row) {
  detail.value = row;
  await nextTick();
  if (row.code && qr.value)
    await QRCode.toCanvas(qr.value, row.code, { width: 196, margin: 3 });
}
function actions(r) {
  if (kind.value === "orders") {
    const a = [],
      s = r.state;
    if (self && s === "待支付") a.push("支付");
    if (!self && s === "待审核")
      a.push(...(r.ended ? ["驳回"] : ["通过", "驳回"]));
    if (!self && s === "待到场") {
      if (r.canCheck) a.push("到场核销");
      if (r.ended) a.push("爽约");
    }
    if (!self && s === "使用中") a.push("完成使用");
    if (self || admin.value) {
      if (s === "待到场" && r.canMove) a.push("改期");
      if (
        ["待支付", "待审核", "待到场"].includes(s) &&
        (!self || r.canMove || s === "待支付")
      )
        a.push("取消预约");
    }
    return a;
  }
  if (kind.value === "accounts")
    return ["修改档案", ...(r.kind === "customer" ? ["入账"] : []), "重置密码"];
  return editable.value ? [editable.value] : [];
}
function edit(action, r = {}) {
  issue.value = "";
  op.value = action;
  target.value = r;
  const defaults = {
    units: 1,
    state: "开放",
    category: "共享实验室",
    cover: "使用须知",
    layout: "网格",
    tone: "蓝色",
    opening: "08:00",
    closing: "18:00",
    duration: 60,
    weekdays: "1234567",
    days: 14,
    todayok: 1,
    capacity: 1,
    daycap: 12,
    charge: "免费",
    price: "0",
    weekend: "0",
    peak: "17:00",
    extra: "0",
    deposit: "0",
    discount: 90,
    minimum: "普通",
    question: "实验用途",
    mandatory: 1,
    charsmax: 80,
    approval: 0,
    enabled: 1,
    pattern: "临时停约",
    day: today.value,
    kind: "customer",
    grade: "普通",
    points: 0,
    usedpass: 0,
    cash: yuan(r.tail).slice(1),
    starts: r.span
      ?.split("、")
      .map((x) => x.slice(0, 5))
      .join(","),
  };
  const d = { op: action };
  for (const key of fieldList.value)
    d[key] =
      r[key] != null
        ? money.includes(key)
          ? (r[key] / 100).toFixed(2)
          : r[key]
        : (defaults[key] ?? "");
  if (r.id) d.id = r.id;
  if (r.revision) d.revision = r.revision;
  if (action === "入账") Object.assign(d, { points: 0, passes: 0, amount: 0 });
  if (action === "预约" || action === "入账") d.token = crypto.randomUUID();
  if (action === "预约")
    Object.assign(d, pick.value, {
      day: date.value,
      starts: chosen.value.map((s) => s.opening).join(","),
      total: sum.value,
      deposit: due.value,
      version: current.value.revision,
    });
  form.value = d;
  dialog.value.showModal();
  nextTick(() => {
    dialog.value.querySelector(".editor-body").scrollTop = 0;
  });
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  issue.value = "";
  try {
    const result = await api("command", form.value);
    dialog.value.close();
    detail.value = null;
    form.value = {};
    if (op.value === "改密") {
      signout();
      return;
    }
    if (op.value === "预约") await go("orders");
    else await load();
    message.value = op.value + "成功 · #" + result.id;
  } catch (e) {
    if (user.value) {
      issue.value = e.message;
      await nextTick();
      dialog.value
        ?.querySelector("[role=alert]")
        ?.scrollIntoView({ block: "nearest" });
    } else error.value = e.message;
  } finally {
    busy.value = false;
  }
}
const description = computed(() => {
  const r = target.value;
  if (op.value === "预约")
    return (
      current.value.title +
      " · " +
      date.value +
      " · " +
      chosen.value.map((v) => v.opening).join("、") +
      " · 总额 " +
      yuan(sum.value) +
      " · 预约应付 " +
      yuan(due.value)
    );
  return (
    {
      支付: "应付 " + yuan(r.deposit) + "，100 积分抵 1 元，次卡抵整笔应付",
      到场核销: "核对现场实收 " + yuan(r.tail) + "，输入会员出示的预约码",
      取消预约:
        "取消后释放时段，预计退还 " +
        (r.usedpass
          ? "1 次"
          : yuan(self && r.fixedback ? Math.min(r.paid, r.fixedback) : r.paid)),
      修改档案: "保存后该账号需重新登录",
      保存日历: "按设备生效，保留已有预约。整日休息和调休适用全天。",
      改期: "同设备同价，填写新时段的开始时间",
      驳回: "释放时段并全额退还已付权益",
      爽约: "记录爽约，已付权益不退。达到处罚次数会限制预约。",
      完成使用: "确认本次预约的全部时段已使用完毕",
      保存设备: "维护和停用将关闭新预约，保留已有记录",
    }[op.value] || ""
  );
});
function caption(k) {
  return k === "memo" && op.value === "预约" ? current.value.question : name(k);
}
function printReceipt() {
  window.print();
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="mobile = !mobile"
    >
      <i class="next-icon next-icon-menu next-medium"></i></button
    ><a href="https://www.zhuatech.cn/" class="brand"
      >知华科技<span>设备仪器预约</span></a
    >
    <div class="spacer"></div>
    <template v-if="user"
      ><small>{{ user.label }}</small
      ><button class="link" @click="edit('改密')">改密</button
      ><button class="link" @click="logout">退出</button></template
    >
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="!loading" class="login-content" @submit.prevent="session(true)">
      <h1>{{ self ? "预约仪器" : "仪器管理" }}</h1>
      <label
        >账号<input v-model.trim="creds.login" autocomplete="username" required
      /></label>
      <label
        >密码<input
          v-model="creds.password"
          type="password"
          autocomplete="current-password"
          required
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button
      ><a :href="self ? '/admin.html' : '/'">{{
        self ? "仪器管理入口" : "预约仪器入口"
      }}</a>
    </form>
  </main>
  <template v-else>
    <div v-if="mobile" class="shade" @click="mobile = false"></div>
    <nav :class="['sidebar', { open: mobile }]">
      <h2>{{ self ? "客户预约" : "仪器管理" }}</h2>
      <button
        v-for="k in nav"
        :key="k"
        :class="{ active: kind === k }"
        :disabled="busy"
        @click="go(k)"
      >
        {{ k === "menu" && !self ? "代客预约" : titles[k] }}
      </button>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go(nav[0])">工作台</button> / {{ title }}
      </div>
      <div v-if="notice" role="status">
        {{ notice }} <button class="link" @click="notice = ''">知道了</button>
      </div>
      <div class="heading">
        <h1>{{ title }}</h1>
        <div class="row-actions">
          <button v-if="!self && kind === 'notices'" @click="voice = !voice">
            {{ voice ? "关闭语音" : "开启语音" }}
          </button>
          <button
            v-if="admin && additions[kind]"
            class="primary"
            @click="edit(kind === 'accounts' ? additions[kind] : editable)"
          >
            {{ additions[kind] }}
          </button>
          <button
            v-if="kind === 'orders' && (self || admin)"
            class="primary"
            @click="go('menu')"
          >
            {{ self ? "预约仪器" : "代客预约" }}</button
          ><button v-if="kind === 'menu'" @click="load()">刷新余量</button>
        </div>
      </div>
      <p v-if="message" role="status">{{ message }}</p>
      <div v-if="loading" class="empty">正在加载…</div>
      <div v-else-if="error" role="alert">
        {{ error }} <button @click="load()">重试</button>
      </div>
      <section
        v-else-if="kind === 'menu' && menu"
        class="order"
        :class="{ teal: current?.tone === '青色' }"
      >
        <template v-if="current">
          <div class="selectors">
            <label
              >仪器与项目<select v-model="pick.project" @change="load()">
                <option v-for="j in menu.projects" :value="j.id" :key="j.id">
                  {{ j.category }} · {{ j.machine }} / {{ j.title }}
                </option>
              </select></label
            >
            <label v-if="!self"
              >会员账号<input
                v-model.trim="memberLogin"
                @change="
                  pick.login = memberLogin;
                  load();
                "
            /></label>
          </div>
          <div class="quote">
            <strong>{{ current.machine }}</strong
            ><span>{{ current.model }} · {{ current.room }}</span
            ><span class="spacer"></span>{{ current.charge }} ·
            {{ current.duration }} 分钟 / 段
          </div>
          <details class="terms">
            <summary>{{ current.cover }}</summary>
            {{ current.instructions }}
          </details>
          <div class="bar">
            <label
              >使用日期
              <input
                v-model="date"
                type="date"
                :min="today"
                :max="dayPlus(today, current.days)"
                @change="load()" /></label
            ><span class="spacer"></span>
            <span v-if="self"
              >{{ menu.wallet.grade }}会员 · 储值
              {{ yuan(menu.wallet.balance) }} · 次卡 {{ menu.wallet.passes }} 次
              · {{ menu.wallet.points }} 积分</span
            >
          </div>
          <div class="dates">
            <button
              v-for="n in Math.min(current.days + 1, 7)"
              :key="n"
              :class="{ chosen: date === dayPlus(today, n - 1) }"
              :disabled="n === 1 && !current.todayok"
              @click="
                date = dayPlus(today, n - 1);
                load();
              "
            >
              {{
                n === 1
                  ? "今天"
                  : "周" +
                    "日一二三四五六"[
                      new Date(dayPlus(today, n - 1)).getUTCDay()
                    ]
              }}<strong>{{ dayPlus(today, n - 1).slice(5) }}</strong>
            </button>
          </div>
          <p v-if="menu.limit" class="terms">{{ menu.limit }}</p>
          <div
            v-if="menu.slots.length"
            class="slots"
            :class="{ compact: current.layout === '清单' }"
          >
            <button
              v-for="v in menu.slots"
              :key="v.opening"
              :aria-pressed="selected.includes(v.opening)"
              :disabled="
                !!menu.limit ||
                !v.remain ||
                (!selected.includes(v.opening) && selected.length >= 12)
              "
              :class="{ chosen: selected.includes(v.opening) }"
              @click="toggle(v.opening)"
            >
              <strong>{{ v.opening }}–{{ v.closing }}</strong
              ><span
                >{{ v.remain ? "余 " + v.remain + " 台" : v.state }} ·
                {{ v.price ? yuan(v.price) : "免费" }}</span
              >
            </button>
          </div>
          <p v-else class="empty">当日未开放，请更换日期或项目</p>
          <div class="quote checkout">
            <span>已选 {{ selected.length }} 段 · 合计 {{ yuan(sum) }}</span
            ><span class="spacer"></span><strong>应付 {{ yuan(due) }}</strong
            ><button
              class="primary"
              :disabled="!selected.length || (!self && !pick.login)"
              @click="edit('预约')"
            >
              填写预约信息
            </button>
          </div>
        </template>
        <p v-else class="empty">暂无开放的仪器项目</p>
      </section>
      <section v-else-if="data" class="results">
        <form v-if="kind !== 'policy'" class="filters" @submit.prevent="search">
          <input
            v-model.trim="draft.q"
            aria-label="关键词"
            :placeholder="
              kind === 'orders' ? '设备、项目、单号或联系人' : '关键词'
            "
          />
          <select v-if="filters[kind]" v-model="draft.state" aria-label="状态">
            <option :value="undefined">全部状态</option>
            <option v-for="st in filters[kind]" :key="st">{{ st }}</option>
          </select>
          <input
            v-if="hasDay"
            v-model="draft.day"
            aria-label="日期"
            type="date"
          />
          <template v-if="['rank', 'stats'].includes(kind)"
            ><select v-model="draft.period" aria-label="周期">
              <option
                v-for="x in kind === 'rank'
                  ? ['年', '月', '日']
                  : ['年', '月', '日', '时段']"
                :key="x"
                :value="x"
              >
                按{{ x }}
              </option></select
            ><input
              v-if="kind === 'rank'"
              v-model="draft.max"
              type="number"
              min="0"
              placeholder="最多预约次数"
          /></template>
          <button class="primary">查询</button
          ><button type="button" @click="reset">重置</button>
          <button
            v-if="admin && ['orders', 'ledger', 'stats', 'rank'].includes(kind)"
            type="button"
            class="setup"
            :disabled="busy"
            @click="exportFile"
          >
            导出 Excel
          </button>
        </form>
        <div v-if="kind === 'ledger'" class="metrics">
          <div v-for="k in ['net', 'cash', 'points', 'passes']" :key="k">
            {{ k === "net" ? "储值净变动" : name(k)
            }}<strong>{{
              ["net", "cash"].includes(k)
                ? yuan(data.summary[k])
                : data.summary[k] || 0
            }}</strong>
          </div>
        </div>
        <div v-if="!data.rows.length" class="empty">
          暂无记录 <button class="link" @click="reset">重置条件</button>
        </div>
        <template v-else>
          <div class="desktop-record-table">
            <table>
              <thead>
                <tr>
                  <th v-for="k in cols" :key="k" :class="{ number: number(k) }">
                    {{ name(k, kind) }}
                  </th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="r in data.rows" :key="r.id">
                  <td
                    v-for="(k, j) in cols"
                    :key="k"
                    :class="{ number: number(k) }"
                  >
                    <template v-if="!j"
                      ><button class="link name" @click="view(r)">
                        {{ show(r, k) }}</button
                      ><span
                        v-if="
                          r.login || kind === 'orders' || kind === 'devices'
                        "
                        class="code-line"
                        >{{ r.login }}
                        {{
                          ["orders", "services"].includes(kind)
                            ? " #" + r.id
                            : ""
                        }}</span
                      ></template
                    >
                    <StatusText
                      v-else-if="k === 'state'"
                      :text="r.state"
                    /><template v-else>{{ show(r, k) }}</template>
                  </td>
                  <td>
                    <div class="row-actions">
                      <button class="link" @click="view(r)">详情</button
                      ><button
                        v-for="a in actions(r).slice(
                          0,
                          kind === 'accounts' ? 2 : 1,
                        )"
                        :key="a"
                        class="link"
                        @click="edit(a, r)"
                      >
                        {{ a === editable ? "编辑" : a }}
                      </button>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="mobile-record-list">
            <article v-for="r in data.rows" :key="r.id">
              <div class="mobile-record-heading">
                <button class="link name" @click="view(r)">
                  {{ show(r, cols[0]) }} {{ r.login }}
                  {{ kind === "orders" ? "#" + r.id : "" }}</button
                ><StatusText v-if="r.state" :text="r.state" />
              </div>
              <p>
                {{
                  cols
                    .slice(1)
                    .filter((k) => k !== "state")
                    .map(
                      (k) =>
                        ([
                          "machine",
                          "title",
                          "day",
                          "span",
                          "category",
                          "model",
                          "room",
                        ].includes(k)
                          ? ""
                          : name(k, kind) + " ") + show(r, k),
                    )
                    .join(" · ")
                }}
              </p>
              <div class="row-actions">
                <button class="link" @click="view(r)">详情</button
                ><button
                  v-for="a in actions(r).slice(0, 2)"
                  :key="a"
                  class="link"
                  @click="edit(a, r)"
                >
                  {{ a === editable ? "编辑" : a }}
                </button>
              </div>
            </article>
          </div>
        </template>
        <div class="pager">
          共 {{ data.summary.total }} 条<button
            :disabled="page <= 1"
            @click="load(page - 1)"
          >
            上一页</button
          >{{ page }} / {{ Math.max(1, Math.ceil(data.summary.total / 10))
          }}<button
            :disabled="page * 10 >= data.summary.total"
            @click="load(page + 1)"
          >
            下一页
          </button>
        </div>
      </section>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer
      v-if="detail"
      :title="title + ' · ' + show(detail, cols[0])"
      @close="detail = null"
    >
      <div class="detail-context">
        #{{ detail.id }} {{ detail.login
        }}<StatusText v-if="detail.state" :text="detail.state" />
      </div>
      <div v-if="detail.code" class="ticket">
        <canvas ref="qr"></canvas><strong>{{ detail.code }}</strong>
        <p>{{ detail.day }} · {{ detail.machine }} · {{ detail.span }}</p>
      </div>
      <div class="action-bar">
        <button
          v-if="kind === 'orders' && detail.state === '已完成'"
          @click="printReceipt"
        >
          打印凭证
        </button>
        <button v-for="a in actions(detail)" :key="a" @click="edit(a, detail)">
          {{ a === editable ? "编辑" : a }}
        </button>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter(
            (k) =>
              labels[k] &&
              !['device'].includes(k) &&
              !['code', 'id', 'revision', 'state', 'enabled'].includes(k),
          )"
          :key="k"
          ><div>{{ name(k, kind) }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div>
    </RecordDrawer>
    <dialog
      ref="dialog"
      class="editor"
      @cancel="busy && $event.preventDefault()"
    >
      <form @submit.prevent="submit">
        <h2>
          {{
            op.startsWith("保存")
              ? (target.id ? "编辑" : "新增") + op.slice(2)
              : op
          }}
          {{ target.machine || target.label || target.title || "" }}
          {{ target.id ? "#" + target.id : "" }}
        </h2>
        <div class="editor-body">
          <p v-if="description" class="context">{{ description }}</p>
          <label v-for="k in fieldList" :key="k"
            ><span>{{ caption(k) }}</span>
            <select v-if="options(k)" v-model="form[k]" required>
              <option v-for="(v, val) in options(k)" :key="val" :value="val">
                {{ v }}
              </option>
            </select>
            <input
              v-else
              v-model="form[k]"
              :type="types(k)"
              :minlength="types(k) === 'password' ? 10 : undefined"
              :required="
                !['agent', 'parking', 'banned'].includes(k) &&
                (k !== 'memo' || op !== '预约' || !!current.mandatory)
              "
              :maxlength="
                types(k) === 'password'
                  ? 72
                  : k === 'memo' && op === '预约'
                    ? current.charsmax
                    : 200
              "
              :placeholder="types(k) === 'password' ? '至少 10 个字符' : ''"
          /></label>
          <p v-if="issue" role="alert">{{ issue }}</p>
        </div>
        <div class="bar">
          <button type="button" :disabled="busy" @click="dialog.close()">
            返回</button
          ><button class="primary" :disabled="busy">确认提交</button>
        </div>
      </form>
    </dialog>
  </template>
</template>
