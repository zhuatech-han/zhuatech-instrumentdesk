import { client, empPass, secret, checks } from "./client.js";
import { execFileSync } from "node:child_process";
import assert from "node:assert/strict";
import { setTimeout as sleep } from "node:timers/promises";
const a = client(),
  m = client(),
  b = client(),
  o = client();
await a.call("session", null, 401);
await a.login();
const today = (await a.call("session")).today;
const day = (n) =>
  new Date(Date.parse(today) + n * 86400000).toISOString().slice(0, 10);
const sql = (s) =>
  execFileSync(
    "docker",
    [
      "compose",
      "--env-file",
      process.env.INSTRUMENT_ENV,
      "exec",
      "-T",
      "mysql",
      "sh",
      "-ec",
      'MYSQL_PWD="$MYSQL_PASSWORD" mysql -N -B -uinstrumentdesk zhuatech_instrumentdesk',
    ],
    { input: s, encoding: "utf8" },
  ).trim();
const menu = (user, project = 1, date = day(1)) =>
  user.call("menu?day=" + date + "&project=" + project);
const row = async (user, id) =>
  (await user.list("orders", { q: id })).rows.find((r) => r.id === id);
const ref = (r) => ({ id: r.id, revision: r.revision });
const race = async (n, c, success = 1) => {
  const results = await Promise.all(Array.from({ length: n }, (_, i) => c(i)));
  const won = results.filter((x) => x.http === 200);
  console.log("race", won.length, "/", n);
  assert.equal(won.length, success);
  return won[0];
};
assert.equal(
  (await a.list("devices")).summary.total,
  0,
  "use a fresh isolated database",
);
await a.call("command", { op: "保存设备" }, 403, false);
const machine = {
  machine: "倒置荧光显微镜",
  room: "生命科学楼 A201",
  model: "MF-210",
  units: 1,
  state: "开放",
};
for (let [i, x] of [
  "倒置荧光显微镜",
  "气相色谱仪",
  "紫外分光光度计",
  "低温离心机",
  "流式细胞仪",
  "热分析仪",
  "共聚焦显微镜",
  "微孔板读数仪",
  "真空干燥箱",
  "超纯水机",
  "激光粒度仪",
  "多功能成像仪",
].entries())
  await a.cmd("保存设备", {
    machine: x,
    room: "生命科学楼 A" + (201 + i),
    model: "MF-" + (210 + i),
    units: (i % 3) + 1,
    state: i === 6 ? "维护" : i === 4 ? "停用" : "开放",
  });
// Pace independent groups below the gateway write budget. Keep each race simultaneous.
await sleep(1550);
await a.cmd("保存设备", machine, 409);
await a.cmd("保存设备", { ...machine, units: -1 }, 400);
const project = {
  device: 1,
  title: "活细胞成像",
  category: "显微分析",
  cover: "成像室使用须知",
  instructions: "请携带样品登记单，使用结束后清洁载物台。",
  layout: "网格",
  tone: "蓝色",
  opening: "08:00",
  closing: "20:00",
  duration: 60,
  weekdays: "1234567",
  days: 30,
  todayok: 1,
  capacity: 1,
  daycap: 12,
  charge: "定金",
  price: "60",
  weekend: "80",
  peak: "17:00",
  extra: "20",
  deposit: "30",
  discount: 80,
  minimum: "普通",
  question: "样品类型",
  mandatory: 1,
  charsmax: 80,
  approval: 0,
  enabled: 1,
};
const free = {
  ...project,
  title: "明场观察",
  opening: "08:30",
  duration: 30,
  charge: "免费",
  price: 0,
  weekend: 0,
  extra: 0,
  deposit: 0,
  layout: "清单",
  tone: "青色",
};
const full = {
  ...project,
  device: 2,
  title: "挥发物分析",
  category: "色谱分析",
  cover: "进样须知",
  instructions: "请先登记样品编号。",
  charge: "按次",
  deposit: 0,
  capacity: 2,
  approval: 1,
};
for (const q of [
  project,
  free,
  full,
  {
    ...free,
    device: 3,
    title: "吸光度测量",
    category: "光谱分析",
    cover: "比色皿使用须知",
    instructions: "请使用光程匹配的比色皿。",
    minimum: "高级",
    weekdays: "1",
    daycap: 1,
  },
])
  await a.cmd("保存项目", q);
await a.cmd("保存项目", { ...project, capacity: 2 }, 400);
await a.cmd("保存项目", { ...project, deposit: 200 }, 409);
for (const [login, label, kind, grade] of [
  ["member", "林同学", "customer", "高级"],
  ["guest", "周同学", "customer", "普通"],
  ["staff", "值班员", "operator", "普通"],
])
  await a.cmd("新增账号", { login, label, kind, grade, password: empPass });
await m.login("member", empPass, "customer");
await b.login("guest", empPass, "customer");
await o.login("staff", empPass, "staff");
await b.list("accounts", {}, 403);
await b.list("orders", { export: true }, 403);
await o.list("ledger", {}, 403);
await sleep(1550);
await o.cmd("保存设备", machine, 403);
await b.cmd("入账", { id: 3, token: secret() }, 403);
const fund = {
  amount: "500",
  points: 1500,
  passes: 3,
  memo: "实验额度",
  token: secret(),
  id: 2,
};
await race(3, () => a.cmd("入账", fund), 3);
assert.equal((await menu(m)).wallet.balance, 50000);
await a.cmd("入账", { ...fund, id: 3 }, 409);
await a.cmd("入账", { ...fund, id: 3, token: secret() });
const data = async (user, j, starts, date = day(1)) => {
  const info = await menu(user, j, date);
  const total = info.slots
    .filter((v) => starts.split(",").includes(v.opening))
    .reduce((x, v) => x + v.price, 0);
  return {
    project: j,
    day: date,
    starts,
    contact: "样品组",
    phone: "13000000000",
    parking: "访客车位 1 个",
    agent: "值班员",
    memo: "培养细胞",
    total,
    deposit: j === 1 ? 3000 : total,
    token: secret(),
    version: 1,
  };
};
await sleep(2000);
const args = await data(m, 1, "08:00,17:00");
assert.equal(
  args.total,
  ([0, 6].includes(new Date(day(1)).getUTCDay()) ? 16000 : 12000) * 0.8 + 1600,
);
for (const changes of [{ total: 1 }, { deposit: 1 }, { version: 2 }])
  await m.cmd("预约", { ...args, ...changes }, 409);
for (const changes of [{ phone: "1" }, { memo: "" }, { starts: "08:00,08:00" }])
  await m.cmd("预约", { ...args, ...changes }, 400);
const first = await m.cmd("预约", { ...args, login: "guest" });
assert.equal((await b.list("orders")).summary.total, 0);
await b.cmd("支付", { id: first.id, revision: 1 }, 403);
assert.equal((await menu(b, 2)).slots[0].remain, 0);
assert.equal((await menu(b, 2)).slots[1].remain, 1);
await b.cmd("预约", await data(b, 2, "08:30,09:00"), 409);
assert.equal((await menu(b, 2)).slots[1].remain, 1);
await sleep(1550);
const pay = { id: first.id, revision: 1, points: 500, usedpass: 0 };
await m.cmd("支付", { ...pay, points: 3001 }, 409);
await race(3, () => m.cmd("支付", pay, [200, 409]));
assert.equal((await menu(m)).wallet.balance, 47500);
const paid = await row(m, first.id);
assert(paid.code);
assert.equal((await row(o, first.id)).code, undefined);
await m.cmd("到场核销", ref(paid), 403);
await o.cmd("到场核销", ref(paid), 409);
await race(4, () => m.cmd("取消预约", ref(paid), [200, 409]));
assert.equal((await menu(m)).wallet.balance, 50000);
assert.equal((await menu(m)).wallet.points, 1500);
assert.equal((await row(m, first.id)).state, "已取消");
await sleep(2000);
const other = await data(b, 2, "08:30");
const winner = await race(8, (i) =>
  i % 2
    ? b.cmd("预约", { ...other, token: secret() }, [200, 409])
    : m.cmd("预约", { ...args, token: secret() }, [200, 409]),
);
await a.cmd("取消预约", ref(await row(a, winner.id)));
await sleep(1550);
const calendar = {
  device: 1,
  day: day(2),
  pattern: "临时停约",
  weekdays: "1234567",
  opening: "08:45",
  closing: "09:45",
  reason: "物镜校准",
  enabled: 1,
};
await a.cmd("保存日历", calendar);
assert.deepEqual(
  (await menu(m, 1, day(2))).slots.slice(0, 3).map((v) => v.state),
  ["停约", "停约", "可约"],
);
await a.cmd("保存日历", { ...calendar, device: 3, pattern: "调休开放" });
await b.cmd("预约", await data(b, 4, "09:00", day(2)), 409);
await m.cmd("预约", await data(m, 4, "09:00,09:30", day(2)), 409);
await m.cmd("预约", await data(m, 4, "09:00", day(2)));
await m.cmd("预约", await data(m, 4, "09:30", day(2)), 409);
await a.cmd("保存设备", { ...machine, state: "维护", id: 1, revision: 1 });
await m.cmd("预约", { ...args, token: secret() }, 409);
await a.cmd("保存设备", { ...machine, id: 1, revision: 1 }, 409);
await a.cmd("保存设备", { ...machine, id: 1, revision: 2 });
await sleep(1550);
const q = await data(b, 3, "11:00", day(3));
const held = await b.cmd("预约", q);
await b.cmd("支付", { id: held.id, revision: 1, points: 0, usedpass: 1 });
assert.equal((await row(b, held.id)).state, "待审核");
await o.cmd("驳回", { id: held.id, revision: 2 });
assert.equal((await menu(b)).wallet.passes, 3);
const re = await b.cmd("预约", { ...q, token: secret() });
await b.cmd("支付", { id: re.id, revision: 1, points: 0, usedpass: 0 });
await o.cmd("通过", { id: re.id, revision: 2 });
await b.cmd("改期", { id: re.id, revision: 3, day: day(3), starts: "12:00" });
assert.equal((await row(b, re.id)).span, "12:00–13:00");
const policy = {
  id: 1,
  revision: 1,
  daily: 1,
  weekly: 12,
  monthly: 50,
  annual: 500,
  future: 30,
  minutes: 15,
  cancelmin: 60,
  fixedback: "12",
  penalty: 1,
  daysban: 3,
};
await sleep(1550);
await a.cmd("保存规则", policy);
await b.cmd("预约", await data(b, 1, "13:00", day(3)), 409);
await b.cmd("取消预约", { id: re.id, revision: 4 });
assert.equal((await row(b, re.id)).returned, q.total);
const fixed = await b.cmd("预约", { ...q, token: secret() });
await b.cmd("支付", { id: fixed.id, revision: 1, points: 0, usedpass: 0 });
await b.cmd("取消预约", { id: fixed.id, revision: 2 });
assert.equal((await row(b, fixed.id)).returned, 1200);
console.log("refund snapshot", q.total, "fixed", 1200);

await a.cmd("保存规则", { ...policy, revision: 2, daily: 4, weekly: 1 });
const sameWeek = new Date(day(2)).getUTCDay() === 1 ? 3 : 1;
await m.cmd("预约", await data(m, 1, "15:00", day(sameWeek)), 409);
await a.cmd("保存规则", { ...policy, revision: 3, daily: 4 });
await sleep(1000);
const arrives = await m.cmd("预约", { ...args, token: secret() });
await m.cmd("支付", { id: arrives.id, revision: 1, points: 0, usedpass: 0 });
const ticket = await row(m, arrives.id);
const timeout = await b.cmd("预约", await data(b, 1, "14:00"));
const tomorrow = await a.cmd("预约", {
  ...(await data(m, 2, "10:30")),
  login: "member",
});
sql(
  "update booking set expires=now()-interval 2 day where id=" +
    timeout.id +
    ";update booking set day='" +
    today +
    "',opening='00:00',closing='23:59' where id=" +
    arrives.id,
);
const input = {
  ...ref(ticket),
  code: ticket.code,
  cash: ((args.total - 3000) / 100).toFixed(2),
};
await o.cmd("到场核销", { ...input, code: "WRONG" }, 409);
await o.cmd("到场核销", { ...input, cash: "0" }, 409);
await race(3, () => o.cmd("到场核销", input, [200, 409]));
await o.cmd("完成使用", { id: arrives.id, revision: 3 });
assert.equal((await row(m, arrives.id)).state, "已完成");
await sleep(16700);
assert.equal((await row(b, timeout.id)).state, "已超时");
assert.equal(
  (await menu(b)).slots.find((v) => v.opening === "14:00").remain,
  1,
);
assert.equal(
  (await m.list("notices", { q: "明日使用提醒 #" + tomorrow.id + " ·" }))
    .summary.total,
  1,
);
let acc = {
  id: 3,
  label: "周同学",
  grade: "普通",
  blocked: 1,
  enabled: 1,
  revision: 1,
};
await a.cmd("修改档案", acc);
await b.call("session", null, 401);
await b.login("guest", empPass, "customer");
await b.cmd("预约", { ...other, token: secret() }, 409);
await a.cmd("修改档案", { ...acc, revision: 2, enabled: 0 });
await b.call("session", null, 401);
await b.login("guest", empPass, "customer", 401);
await a.cmd("修改档案", { ...acc, revision: 3, blocked: 0 });
await b.call("session", null, 401);
for (const kind of [
  "devices",
  "projects",
  "accounts",
  "orders",
  "ledger",
  "notices",
  "audit",
  "stats",
  "rank",
  "pauses",
  "policy",
])
  assert(
    (
      await a.list(kind, {
        period: "日",
        ...(kind === "stats" ? { day: today } : {}),
      })
    ).summary.total > 0,
    kind,
  );
assert.equal(
  (await a.list("stats", { day: today, period: "时段" })).rows.length,
  2,
);
assert((await a.list("rank", { max: 0 })).rows.length > 0);
assert.equal((await a.list("ledger", { state: "尾款" })).summary.total, 1);
await sleep(1100);
await b.login("guest", empPass, "customer");
const missing = await b.cmd("预约", await data(b, 2, "15:30", day(7)));
sql("update booking set day='" + day(-1) + "' where id=" + missing.id);
await o.cmd("爽约", { id: missing.id, revision: 1 });
await b.cmd("预约", { ...other, token: secret() }, 409);
await a.cmd("修改档案", { ...acc, revision: 4, blocked: 0, banned: "" });
await sleep(1550);
const close = await m.cmd("预约", await data(m, 2, "13:30", day(6)));
sql("update booking set cancelmin=20000 where id=" + close.id);
await m.cmd("取消预约", { id: close.id, revision: 1 }, 409);
await a.cmd("取消预约", { id: close.id, revision: 1 });
await a.cmd("保存日历", {
  ...calendar,
  day: day(8),
  pattern: "每周停约",
  reason: "每周例检",
});
assert.equal((await menu(m, 1, day(15))).slots[0].state, "停约");
await a.cmd("保存日历", {
  ...calendar,
  day: day(8),
  pattern: "整日休息",
  reason: "仪器停机",
});
assert.equal((await menu(m, 1, day(8))).slots.length, 0);
assert.equal((await menu(m, 1, day(31))).slots.length, 0);
const d1 = await data(m, 3, "09:00", day(5));
await b.login("guest", empPass, "customer");
const d2 = await data(b, 3, "09:00", day(5));
const wins = await Promise.all([m.cmd("预约", d1), b.cmd("预约", d2)]);
assert.equal((await menu(m, 3, day(5))).slots[1].remain, 0);
for (let w of wins) await a.cmd("取消预约", { id: w.id, revision: 1 });
console.log("capacity 2, member penalty, cancellation cutoff, calendar OK");
console.log("API OK", checks);
