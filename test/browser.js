import { chromium } from "playwright";
import { base, env, empPass } from "./client.js";
import { mkdirSync, readFileSync } from "node:fs";
import { unzipSync, strFromU8 } from "fflate";
import assert from "node:assert/strict";
const dir = "review/screens/";
mkdirSync(dir, { recursive: true });
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" }),
  errors = [];
console.log("Chromium", b.version());
let p,
  shots = 0;
const widths = [
  [1440, 900],
  [1366, 768],
  [768, 980],
  [721, 890],
  [720, 900],
  [421, 860],
  [420, 860],
  [390, 844],
  [360, 800],
  [320, 790],
];
const button = (t) =>
  p
    .getByRole("button", { name: t, exact: true })
    .filter({ visible: true })
    .first();
const click = (t) => button(t).click();
const size = ([width, height]) => p.setViewportSize({ width, height });
const ready = async () => {
  await p
    .locator(".empty")
    .filter({ hasText: "正在加载" })
    .waitFor({ state: "hidden" });
  await p.waitForTimeout(140);
  let err = await p.locator("[role=alert]:visible").allTextContents();
  assert(!err.length, err.join());
};
async function shot(name) {
  await p.waitForTimeout(110);
  assert(
    await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth),
    name + " width",
  );
  await p.screenshot({ path: dir + name + ".png", fullPage: false });
  shots++;
}
async function login(login, width, self = false) {
  p = await b.newPage({ locale: "zh-CN", timezoneId: "Asia/Shanghai" });
  p.setDefaultTimeout(7500);
  p.on("pageerror", (e) => errors.push(e.message));
  await size(width);
  await p.goto(base + (self ? "/" : "/admin.html"));
  await p.getByLabel("账号").fill(login);
  await p
    .getByLabel("密码")
    .fill(login === "admin" ? env.ADMIN_PASSWORD : empPass);
  await click("登录");
  await p.locator("main.workspace").waitFor();
  await ready();
}
async function nav(t) {
  if (p.viewportSize().width <= 720) await click("菜单");
  await p.locator("nav").getByText(t, { exact: true }).click();
  await ready();
}
async function submit() {
  await click("确认提交");
  await p.locator(".editor").waitFor({ state: "hidden" });
  await p.locator("[role=status]").last().waitFor();
  await ready();
}
async function cycle(prefix) {
  for (let w of widths) {
    await size(w);
    await ready();
    assert.equal(await p.locator(".menu-toggle").isVisible(), w[0] <= 720);
    await p.mouse.move(0, 0);
    await shot(prefix + "-" + w[0]);
    if (prefix === "orders") {
      await click("详情");
      await shot("detail-" + w[0]);
      await click("关闭详情");
    } else {
      await click("填写预约信息");
      await shot("editor-" + w[0]);
      await click("返回");
    }
    console.log(prefix, ...w);
  }
}
async function exportSheet(t) {
  const download = p.waitForEvent("download");
  await click("导出 Excel");
  const xml = strFromU8(
    unzipSync(readFileSync(await (await download).path()))[
      "xl/worksheets/sheet1.xml"
    ],
  );
  assert(!xml.includes("<f>"));
  let n = xml.split("<row>").length - 2;
  assert(n > 0);
  console.log("XLSX", t, n);
}
try {
  await login("admin", widths[0]);
  await p.evaluate(async () => {
    for (let f of ["NextIcon", "WindIcon"])
      if (!(await document.fonts.load("16px " + f)).length) throw Error(f);
  });
  await cycle("orders");
  await size(widths[0]);
  await exportSheet("预约记录");
  await nav("设备台账");
  await shot("devices");
  await click("下一页");
  await click("倒置荧光显微镜");
  await p.locator(".record-drawer").getByText("编辑", { exact: true }).click();
  await p.getByLabel("所在位置").fill("生命科学楼 A211");
  await p.route(
    "**/api/command",
    (r) =>
      r.fulfill({ status: 409, json: { message: "记录已变更，请刷新核对" } }),
    { times: 1 },
  );
  await click("确认提交");
  await p.getByRole("alert").waitFor();
  assert.equal(await p.getByLabel("所在位置").inputValue(), "生命科学楼 A211");
  await shot("conflict");
  await submit();
  await p.getByLabel("关键词").fill("倒置");
  await p.getByLabel("关键词").press("Enter");
  await ready();
  await p
    .locator(".desktop-record-table")
    .getByText("生命科学楼 A211")
    .waitFor();
  await p.route(
    "**/api/page?*",
    (r) => r.fulfill({ status: 503, json: { message: "数据库繁忙，请重试" } }),
    { times: 1 },
  );
  await click("查询");
  await p.getByRole("alert").waitFor();
  await shot("retry");
  await click("重试");
  await ready();
  for (const [key, t] of Object.entries({
    projects: "预约项目",
    pauses: "停约与调休",
    accounts: "账号与会员",
    policy: "预约规则",
    ledger: "收支流水",
    stats: "使用统计",
    rank: "会员频次",
    audit: "操作日志",
    notices: "站内通知",
  })) {
    await size(widths[0]);
    await nav(t);
    await shot(key);
    if (["ledger", "stats", "rank"].includes(key)) await exportSheet(t);
    if (key === "stats") {
      await p.getByLabel("周期").selectOption("时段");
      await click("查询");
      await ready();
      await shot("segments");
    }
    await size([360, 800]);
    await shot(key + "-360");
    if (["projects", "policy", "pauses"].includes(key)) {
      await click("编辑");
      await shot(key + "-edit");
      await click("返回");
    }
  }
  await click("退出");
  await p.getByLabel("账号").waitFor();
  await p.close();
  await login("member", widths[0], true);
  await p.locator(".dates button").nth(4).click();
  await ready();
  await p.locator(".slots button").nth(1).click();
  await p.locator(".slots button").nth(2).click();
  assert.equal(await p.locator(".slots .chosen").count(), 2);
  await cycle("menu");
  await size([390, 844]);
  await click("填写预约信息");
  await p.getByLabel("联系人").fill("样品组");
  await p.getByLabel("手机号").fill("13000000000");
  await p.getByLabel("样品类型").fill("细胞切片");
  await shot("fill");
  await submit();
  await click("支付");
  await p.getByLabel("积分", { exact: false }).last().fill("100");
  await shot("pay");
  await submit();
  await click("详情");
  await p.locator(".ticket canvas").waitFor();
  assert(await p.locator(".ticket canvas").evaluate((c) => c.width > 0));
  await p
    .locator(".record-drawer")
    .getByText("取消预约", { exact: true })
    .click();
  await submit();
  await shot("mine");
  await nav("站内通知");
  await shot("inbox");
  await click("退出");
  await p.close();
  await login("staff", [360, 800]);
  await shot("operator");
  assert.equal(await p.locator("nav").getByText("账号与会员").count(), 0);
  await click("退出");
  console.log("Browser OK", shots, "screens");
  assert.deepEqual(errors, []);
} catch (e) {
  console.log(await p.locator("[role=alert]").allTextContents());
  await p.screenshot({ path: dir + "failure.png" });
  throw e;
} finally {
  await b.close();
}
