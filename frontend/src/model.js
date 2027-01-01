export const titles = {
  devices: "设备台账",
  projects: "预约项目",
  pauses: "停约与调休",
  orders: "预约记录",
  menu: "预约仪器",
  accounts: "账号与会员",
  policy: "预约规则",
  ledger: "收支流水",
  stats: "使用统计",
  rank: "会员频次",
  notices: "站内通知",
  audit: "操作日志",
};
export const columns = {
  devices: "machine model room units state",
  projects: "title machine state charge price weekend capacity",
  pauses: "machine pattern day opening closing reason state",
  orders: "title machine state day span total",
  accounts: "label kind grade state balance points passes",
  policy: "daily weekly monthly annual future minutes cancelmin",
  ledger: "label state booking delta cash balance created",
  stats: "title machine orders done usedminutes prepaid cash",
  rank: "label orders done missed prepaid cash",
  notices: "content created",
  audit: "event actor target state created",
};
export const labels = {
  id: "编号",
  machine: "设备名称",
  model: "型号",
  room: "所在位置",
  units: "共享台数",
  state: "状态",
  device: "设备",
  title: "预约项目",
  category: "栏目",
  instructions: "预约须知",
  cover: "须知封面标题",
  layout: "时段模板",
  tone: "选中色",
  opening: "开始时间",
  closing: "结束时间",
  duration: "每段分钟数",
  weekdays: "星期（周一至日为 1–7）",
  days: "提前天数",
  todayok: "可约当天",
  capacity: "每段名额",
  daycap: "每日名额（段）",
  charge: "收费方式",
  price: "平日价",
  weekend: "周末价",
  peak: "加价起点",
  extra: "每段加价",
  deposit: "定金",
  discount: "高级会员支付比例（%）",
  minimum: "最低会员等级",
  question: "自定义问题",
  mandatory: "必须回答",
  charsmax: "回答字数上限",
  approval: "人工审核",
  enabled: "启用",
  day: "日期",
  pattern: "日历类型",
  reason: "原因",
  span: "预约时段",
  total: "总价",
  paid: "已付抵扣额",
  tail: "待收尾款",
  returned: "已退抵扣额",
  usedpoints: "抵扣积分",
  usedpass: "使用次卡",
  contact: "联系人",
  phone: "手机号",
  parking: "车位预留",
  agent: "代订员工",
  memo: "备注",
  created: "创建时间",
  createdby: "录入人",
  updated: "更新时间",
  expires: "支付截止",
  arrival: "到场时间",
  finished: "完成时间",
  label: "姓名",
  login: "账号",
  password: "新密码",
  oldpassword: "当前密码",
  kind: "角色",
  grade: "会员等级",
  blocked: "黑名单",
  banned: "限制至（含）",
  balance: "储值余额",
  points: "积分",
  passes: "次卡次数",
  amount: "入账金额",
  booking: "预约单号",
  delta: "储值变动",
  cash: "实收尾款",
  orders: "预约数",
  done: "已完成",
  checked: "核销数",
  missed: "爽约",
  utilization: "名额利用率（%）",
  usedminutes: "核销机时（分钟）",
  prepaid: "预付抵扣额",
  daily: "每日限单",
  weekly: "每周限单",
  monthly: "每月限单",
  annual: "每年限单",
  future: "今日起限单",
  minutes: "支付时限（分）",
  cancelmin: "改退提前（分）",
  fixedback: "固定退款（0 全退）",
  penalty: "每爽约几次处罚（0 关闭）",
  daysban: "处罚天数",
  actor: "操作人",
  event: "操作",
  target: "对象",
  content: "通知内容",
  starts: "开始时间（英文逗号分隔）",
  code: "预约码",
  equipment: "设备状态",
};
export const fields = {
  保存设备: "machine model room units state",
  保存项目:
    "device title category cover instructions layout tone opening closing duration weekdays days todayok capacity daycap charge price weekend peak extra deposit discount minimum question mandatory charsmax approval enabled",
  保存日历: "device pattern day weekdays opening closing reason enabled",
  保存规则:
    "daily weekly monthly annual future minutes cancelmin fixedback penalty daysban",
  新增账号: "login label kind grade password",
  修改档案: "label grade blocked banned enabled",
  重置密码: "password",
  改密: "oldpassword password",
  入账: "amount points passes memo",
  预约: "contact phone memo parking agent",
  支付: "points usedpass",
  到场核销: "code cash",
  改期: "day starts",
};
const list = (s) => Object.fromEntries(s.split(" ").map((k) => [k, k])),
  yes = { 0: "否", 1: "是" };
export const choices = {
  state: list("开放 维护 停用"),
  charge: list("免费 定金 按次"),
  minimum: list("普通 高级"),
  grade: list("普通 高级"),
  pattern: list("临时停约 每周停约 长期停约 整日休息 调休开放"),
  layout: list("网格 清单"),
  tone: list("蓝色 青色"),
  kind: { customer: "会员", operator: "核销员" },
  enabled: yes,
  todayok: yes,
  mandatory: yes,
  approval: yes,
  blocked: yes,
  usedpass: yes,
};
export const filters = {
  devices: Object.keys(choices.state),
  projects: ["启用", "暂停"],
  pauses: ["启用", "暂停"],
  orders: "待支付 待审核 待到场 使用中 已完成 已取消 已驳回 已超时 爽约".split(
    " ",
  ),
  accounts: ["启用", "受限", "冻结"],
  audit: ["成功", "失败", "拒绝"],
  ledger: ["入账", "支付", "尾款", "退款"],
};
export const money =
    "price weekend extra deposit total paid returned tail amount cash balance delta prepaid fixedback".split(
      " ",
    ),
  yuan = (n) => "¥" + (Number(n || 0) / 100).toFixed(2);
const numeric =
  "units duration days capacity daycap discount charsmax points passes daily weekly monthly annual future minutes cancelmin penalty daysban orders done missed checked utilization usedminutes".split(
    " ",
  );
export const number = (k) => money.includes(k) || numeric.includes(k);
export const types = (k) =>
  ["opening", "closing", "peak"].includes(k)
    ? "time"
    : ["day", "banned"].includes(k)
      ? "date"
      : k.includes("password")
        ? "password"
        : numeric.includes(k)
          ? "number"
          : k === "phone"
            ? "tel"
            : "text";
export const name = (k, kind) =>
  k === "deposit" && kind === "orders" ? "预约应付" : labels[k];
export const show = (r, k) =>
  r[k] == null || r[k] === ""
    ? "—"
    : money.includes(k)
      ? yuan(r[k])
      : (choices[k]?.[r[k]] ??
        String(r[k]).replace(/^(\d{4}-\d\d-\d\d)T/, "$1 "));
