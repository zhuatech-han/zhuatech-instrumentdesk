package cn.zhuatech.instrumentdesk;

import static cn.zhuatech.instrumentdesk.Rules.*;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  private final JdbcTemplate db;
  private final BCryptPasswordEncoder encoder;

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  static int n(Map<String, ?> r, String key) {
    return Integer.parseInt(r.get(key).toString());
  }

  static long amount(Map<String, ?> r, String key) {
    return Long.parseLong(r.get(key).toString());
  }

  static String s(Map<String, ?> r, String key) {
    return r.get(key).toString();
  }

  static void checkState(boolean ok, String msg) {
    if (!ok) throw new Problem(409, msg);
  }

  static int number(Map<String, String> d, String k, int min, int max) {
    String v = field(d, k, 9);
    if (!v.matches("[0-9]+") || Integer.parseInt(v) < min || Integer.parseInt(v) > max)
      throw new Problem(k + " 范围 " + min + "–" + max);
    return Integer.parseInt(v);
  }

  static LocalDate date(String v) {
    try {
      return LocalDate.parse(v);
    } catch (Exception e) {
      throw new Problem("日期无效");
    }
  }

  static String clock(Map<String, String> d, String key) {
    String v = field(d, key, 5);
    if (!v.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) throw new Problem("时间无效");
    return v;
  }

  static String optional(Map<String, String> d, String k, int max) {
    return d.get(k) == null || d.get(k).isBlank() ? "" : field(d, k, max);
  }

  Map<String, Object> one(String sql, Object... a) {
    var rows = db.queryForList(sql, a);
    if (rows.size() != 1) throw new Problem(404, "记录不存在");
    return rows.getFirst();
  }

  int count(String sql, Object... a) {
    return db.queryForObject(sql, Integer.class, a);
  }

  int last() {
    return count("select last_insert_id()");
  }

  User active(User u, boolean writing) {
    if (u == null
        || count(
                "select count(*) from account where id=? and enabled=1 and revision=?",
                u.id(),
                u.revision())
            != 1) throw new Problem(401, "请重新登录");
    return u;
  }

  void audit(String actor, String op, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created)values(?,?,?,?,?)",
        actor,
        op,
        target,
        result,
        now());
  }

  void tell(int recipient, String content) {
    db.update(
        "insert into notice(recipient,content,created) values(?,?,?)", recipient, content, now());
  }

  static final Set<String> OPS =
      Set.of(
          "保存设备", "保存项目", "保存日历", "保存规则", "新增账号", "修改档案", "重置密码", "入账", "改密", "预约", "改期", "通过",
          "驳回", "支付", "取消预约", "到场核销", "完成使用", "爽约");

  static long price(Map<String, String> d, String k) {
    String v = field(d, k, 12);
    return v.equals("0") || v.matches("0[.]0{1,2}") ? 0 : money(v);
  }

  static String days(Map<String, String> d) {
    String v = field(d, "weekdays", 7);
    if (!v.matches("[1-7]+")) throw new Problem("星期请用 1 至 7 表示");
    return v;
  }

  static String end(Map<String, String> d) {
    String v = clock(d, "closing");
    if (v.compareTo(clock(d, "opening")) <= 0) throw new Problem("结束须晚于开始");
    return v;
  }

  static int flag(Map<String, String> d, String k) {
    return number(d, k, 0, 1);
  }

  void revision(Map<String, Object> r, Map<String, String> d) {
    checkState(n(r, "revision") == id(d, "revision"), "记录已变更，请刷新核对");
  }

  Map<String, Object> lock() {
    return one("select * from policy where id=1 for update");
  }

  @Transactional
  public Object command(User u, Map<String, String> d) {
    if (d.containsValue(null)) throw new Problem("参数不可为空");
    var p = lock();
    active(u, true);
    String op = field(d, "op", 24);
    int i = d.containsKey("id") ? id(d, "id") : 0;
    String token = null, hash = null;
    if (op.equals("入账")) u.require(u.admin());
    if (op.equals("预约")) u.require(u.customer() || u.admin());
    if (Set.of("入账", "预约").contains(op)) {
      token = field(d, "token", 48);
      if (!token.matches("[a-f0-9-]{32,48}")) throw new Problem("请刷新后提交");
      try {
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        new TreeMap<>(d)
            .forEach(
                (k, v) -> {
                  digest.update(
                      (k.length() + ":" + k + v.length() + ":" + v)
                          .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                });
        hash = HexFormat.of().formatHex(digest.digest());
      } catch (java.security.NoSuchAlgorithmException e) {
        throw new IllegalStateException(e);
      }
      var previous = db.queryForList("select * from request_log where token=?", token);
      if (!previous.isEmpty()) {
        var r = previous.getFirst();
        checkState(n(r, "actor") == u.id() && r.get("fingerprint").equals(hash), "请勿重复提交");
        return Map.of("id", r.get("ref"));
      }
    }
    switch (op) {
      case "保存设备" -> {
        u.require(u.admin());
        var state = field(d, "state", 8);
        if (!Set.of("开放", "维护", "停用").contains(state)) throw new Problem("状态无效");
        i =
            save(
                "device",
                i,
                d,
                "machine,model,room,units,state",
                field(d, "machine", 50),
                field(d, "model", 50),
                field(d, "room", 50),
                number(d, "units", 1, 999),
                state);
      }
      case "保存项目" -> {
        u.require(u.admin());
        int device = id(d, "device");
        var machine = one("select * from device where id=?", device);
        int duration = number(d, "duration", 10, 720);
        checkState(minute(end(d)) - minute(clock(d, "opening")) >= duration, "时长超过开放区间");
        String charge = option(d, "charge", "按次", "定金", "免费");
        long price = price(d, "price"),
            weekend = price(d, "weekend"),
            deposit = price(d, "deposit"),
            extra = price(d, "extra");
        if (charge.equals("免费"))
          checkState(price + weekend + deposit + extra == 0, "免费项目请将价格和定金设为零");
        else
          checkState(
              price > 0
                  && weekend > 0
                  && (charge.equals("定金")
                      ? deposit > 0 && deposit <= Math.min(price, weekend)
                      : deposit == 0),
              "请检查平日价、周末价和定金");
        i =
            save(
                "project",
                i,
                d,
                "device,title,category,instructions,cover,layout,tone,opening,closing,duration,weekdays,days,todayok,capacity,daycap,charge,price,weekend,peak,extra,deposit,discount,minimum,question,mandatory,charsmax,approval,enabled",
                device,
                field(d, "title", 50),
                field(d, "category", 25),
                field(d, "instructions", 200),
                field(d, "cover", 48),
                option(d, "layout", "网格", "清单"),
                option(d, "tone", "蓝色", "青色"),
                clock(d, "opening"),
                end(d),
                duration,
                days(d),
                number(d, "days", 1, 180),
                flag(d, "todayok"),
                number(d, "capacity", 1, n(machine, "units")),
                number(d, "daycap", 1, 99999),
                charge,
                price,
                weekend,
                clock(d, "peak"),
                extra,
                deposit,
                number(d, "discount", 1, 100),
                option(d, "minimum", "普通", "高级"),
                field(d, "question", 48),
                flag(d, "mandatory"),
                number(d, "charsmax", 1, 200),
                flag(d, "approval"),
                flag(d, "enabled"));
      }
      case "保存日历" -> {
        u.require(u.admin());
        int device = id(d, "device");
        one("select id from device where id=?", device);
        String pattern = option(d, "pattern", "临时停约", "每周停约", "长期停约", "调休开放", "整日休息");
        i =
            save(
                "exception_slot",
                i,
                d,
                "device,day,pattern,weekdays,opening,closing,reason,enabled",
                device,
                date(d.get("day")),
                pattern,
                days(d),
                clock(d, "opening"),
                end(d),
                field(d, "reason", 80),
                flag(d, "enabled"));
      }
      case "保存规则" -> {
        u.require(u.admin());
        i =
            save(
                "policy",
                1,
                d,
                "daily,weekly,monthly,annual,future,minutes,cancelmin,fixedback,penalty,daysban",
                number(d, "daily", 1, 999),
                number(d, "weekly", 1, 9999),
                number(d, "monthly", 1, 99999),
                number(d, "annual", 1, 999999),
                number(d, "future", 1, 99999),
                number(d, "minutes", 1, 120),
                number(d, "cancelmin", 0, 10080),
                price(d, "fixedback"),
                number(d, "penalty", 0, 1000),
                number(d, "daysban", 1, 365));
      }
      case "新增账号" -> {
        u.require(u.admin());
        String login = field(d, "login", 32);
        if (!login.matches("[a-z][a-z0-9_]{2,31}"))
          throw new Problem("账号用小写字母开头，限 3–32 位字母、数字或下划线");
        db.update(
            "insert into account(login,label,passhash,kind,created,grade) values(?,?,?,?,?,?)",
            login,
            field(d, "label", 32),
            encoder.encode(password(d.get("password"))),
            option(d, "kind", "operator", "customer"),
            now(),
            option(d, "grade", "普通", "高级"));
        i = last();
      }
      case "修改档案", "重置密码", "改密" -> {
        if (op.equals("改密")) i = u.id();
        else u.require(u.admin() && i != u.id());
        var a = one("select * from account where id=?", i);
        if (op.equals("改密")) {
          if (!encoder.matches(field(d, "oldpassword", 72), s(a, "passhash")))
            throw new Problem("当前密码错误");
        } else revision(a, d);
        if (op.equals("修改档案"))
          save(
              "account",
              i,
              d,
              "label,grade,blocked,enabled,banned",
              field(d, "label", 32),
              option(d, "grade", "普通", "高级"),
              flag(d, "blocked"),
              flag(d, "enabled"),
              optional(d, "banned", 10).isEmpty() ? null : date(d.get("banned")));
        else
          db.update(
              "update account set passhash=?,revision=revision+1 where id=?",
              encoder.encode(password(d.get("password"))),
              i);
      }
      case "入账" -> {
        u.require(u.admin());
        one("select id from account where id=? and kind='customer'", i);
        int passes = number(d, "passes", 0, 9999), points = number(d, "points", 0, 999999);
        long val = price(d, "amount");
        checkState(val + passes + points > 0, "入账不可为空");
        post(i, u.id(), null, "入账", val, points, passes, 0, field(d, "memo", 80));
      }
      case "预约" -> {
        u.require(u.admin() || u.customer());
        i = reserve(u, d, p, null);
      }
      case "支付", "取消预约", "通过", "驳回", "到场核销", "完成使用", "爽约", "改期" -> handle(u, d, p, op, i);
      default -> throw new Problem("操作无效");
    }
    if (token != null) db.update("insert into request_log values(?,?,?,?)", token, u.id(), hash, i);
    audit(u.login(), op, "ID " + i, "成功");
    return Map.of("id", i);
  }

  int save(String table, int i, Map<String, String> d, String keys, Object... values) {
    String set = keys.replace(",", "=?,") + "=?";
    if (i == 0) {
      db.update("insert into " + table + " set " + set, values);
      return last();
    }
    revision(one("select revision from " + table + " where id=?", i), d);
    db.update("update " + table + " set " + set + ",revision=revision+1 where id=" + i, values);
    return i;
  }

  static String option(Map<String, String> d, String k, String... values) {
    String v = field(d, k, 12);
    if (!Arrays.asList(values).contains(v)) throw new Problem("选项无效");
    return v;
  }

  static int minute(String h) {
    return LocalTime.parse(h).toSecondOfDay() / 60;
  }

  static String time(int m) {
    return LocalTime.of(m / 60, m % 60).toString();
  }

  static boolean overlaps(String a, String b, String x, String y) {
    return a.compareTo(y) < 0 && b.compareTo(x) > 0;
  }

  static long rate(long v, int percent) {
    return (v * percent + 50) / 100;
  }

  record Slot(String opening, String closing, int remain, String state, long price, int capacity) {}

  static final String ACTIVE = "state not in ('已取消','已超时','已驳回','爽约')";
  static final String PROJECT =
      "select p.*,d.machine,d.model,d.room,d.units,d.state equipment from project p join device d on p.device=d.id";

  Map<String, Object> member(int c) {
    return one(
        "select id,grade,blocked,banned,enabled,balance,passes,points from account where kind='customer' and id=?",
        c);
  }

  static void eligible(Map<String, Object> a, Map<String, Object> j) {
    checkState(
        n(a, "enabled") == 1
            && n(a, "blocked") == 0
            && (a.get("banned") == null || date(s(a, "banned")).isBefore(now().toLocalDate())),
        "会员预约受限");
    checkState(j.get("minimum").equals("普通") || a.get("grade").equals("高级"), "仅限高级会员");
  }

  // Evaluate occupancy at each change of interval, including intervals from other projects.
  static int left(
      List<Map<String, Object>> occupied,
      int start,
      int finish,
      int units,
      int cap,
      int project,
      int customer) {
    int free = Math.min(units, cap);
    var events = new TreeMap<Integer, int[]>();
    for (var r : occupied) {
      int x = Math.max(start, minute(s(r, "opening"))),
          y = Math.min(finish, minute(s(r, "closing")));
      if (x >= y) continue;
      if (n(r, "customer") == customer) return 0;
      for (int at : new int[] {x, y}) {
        int[] change = events.computeIfAbsent(at, k -> new int[2]);
        int inc = at == x ? 1 : -1;
        change[0] += inc;
        if (n(r, "project") == project) change[1] += inc;
      }
    }
    for (var v : events.values()) {
      units -= v[0];
      cap -= v[1];
      free = Math.min(free, Math.min(units, cap));
    }
    return Math.max(0, free);
  }

  List<Slot> availability(Map<String, Object> j, Map<String, Object> a, LocalDate day, int except) {
    var t = now();
    var today = t.toLocalDate();
    int weekday = day.getDayOfWeek().getValue(),
        project = n(j, "id"),
        device = n(j, "device"),
        c = n(a, "id");
    String wd = "" + weekday;
    var result = new ArrayList<Slot>();
    if (day.isBefore(today)
        || day.isAfter(today.plusDays(n(j, "days")))
        || day.equals(today) && n(j, "todayok") == 0
        || n(j, "enabled") == 0
        || !j.get("equipment").equals("开放")) return result;
    var pauses =
        db.queryForList(
            "select * from exception_slot where device=? and enabled=1 and (day=? or (day<=? and (pattern='长期停约' or (pattern='每周停约' and locate(?,weekdays)>0))))",
            device,
            day,
            day,
            wd);
    if (pauses.stream().anyMatch(h -> h.get("pattern").equals("整日休息"))
        || !s(j, "weekdays").contains(wd)
            && pauses.stream().noneMatch(h -> h.get("pattern").equals("调休开放"))) return result;
    var busy =
        db.queryForList(
            "select b.project,b.customer,g.opening,g.closing from booking b join segment g on b.id=g.booking where b.day=? and b.device=? and b.id<>? and (b.state<>'待支付' or b.expires>?) and "
                + ACTIVE,
            day,
            device,
            except,
            t);
    int budget =
        n(j, "daycap") - (int) busy.stream().filter(r -> n(r, "project") == project).count();
    int duration = n(j, "duration"), cap = Math.min(n(j, "capacity"), n(j, "units"));
    for (int m = minute(s(j, "opening")); m + duration <= minute(s(j, "closing")); m += duration) {
      String start = time(m), end = time(m + duration);
      boolean closed =
          pauses.stream()
              .anyMatch(
                  h ->
                      s(h, "pattern").endsWith("停约")
                          && overlaps(start, end, s(h, "opening"), s(h, "closing")));
      boolean past = !day.atTime(LocalTime.parse(start)).isAfter(t);
      int remaining =
          past || closed
              ? 0
              : Math.max(
                  0, Math.min(budget, left(busy, m, m + duration, n(j, "units"), cap, project, c)));
      long price =
          amount(j, weekday > 5 ? "weekend" : "price")
              + (start.compareTo(s(j, "peak")) >= 0 ? amount(j, "extra") : 0);
      price = rate(price, a.get("grade").equals("高级") ? n(j, "discount") : 100);
      result.add(
          new Slot(
              start,
              end,
              remaining,
              past ? "已过时" : closed ? "停约" : remaining > 0 ? "可约" : "已满",
              price,
              cap));
    }
    return result;
  }

  void quota(Map<String, Object> p, int c, LocalDate day, int except) {
    var week = day.with(java.time.DayOfWeek.MONDAY);
    var month = day.withDayOfMonth(1);
    var year = day.withDayOfYear(1);
    var counts =
        one(
            "select count(if(day=?,1,null)) daily,count(if(day>=? and day<?,1,null)) weekly,count(if(day>=? and day<?,1,null)) monthly,count(if(day>=? and day<?,1,null)) annual,count(if(day>=?,1,null)) future from booking where customer=? and id<>? and state not in ('已取消','已驳回','已超时') and (state<>'待支付' or expires>?)",
            day,
            week,
            week.plusWeeks(1),
            month,
            month.plusMonths(1),
            year,
            year.plusYears(1),
            now().toLocalDate(),
            c,
            except,
            now());
    for (var k : List.of("daily", "weekly", "monthly", "annual", "future"))
      checkState(n(counts, k) < n(p, k), "已达会员预约次数上限");
  }

  int reserve(User u, Map<String, String> d, Map<String, Object> p, Map<String, Object> old) {
    int c =
        old != null
            ? n(old, "customer")
            : u.customer()
                ? u.id()
                : n(
                    one(
                        "select id from account where login=? and kind='customer'",
                        field(d, "login", 32)),
                    "id");
    int project = old != null ? n(old, "project") : id(d, "project"),
        i = old == null ? 0 : n(old, "id");
    var j = one(PROJECT + " where p.id=?", project);
    var a = member(c);
    eligible(a, j);
    LocalDate day = date(d.get("day"));
    quota(p, c, day, i);
    var requested = Arrays.asList(field(d, "starts", 80).split(",", -1));
    if (requested.size() > 12 || new HashSet<>(requested).size() != requested.size())
      throw new Problem("请选 1–12 个不重复时段");
    var slots =
        availability(j, a, day, i).stream()
            .filter(v -> requested.contains(v.opening()) && v.remain() > 0)
            .toList();
    checkState(slots.size() == requested.size(), "时段不可用，请刷新余量");
    checkState(
        count(
                    "select count(*) from booking b join segment g on g.booking=b.id where b.project=? and b.day=? and b.id<>? and (state<>'待支付' or expires>?) and "
                        + ACTIVE,
                    project,
                    day,
                    i,
                    now())
                + slots.size()
            <= n(j, "daycap"),
        "已达当日时段上限");
    long total = check(slots.stream().mapToLong(Slot::price).sum(), "总额");
    long upfront = j.get("charge").equals("定金") ? Math.min(total, amount(j, "deposit")) : total;
    String start = slots.getFirst().opening(),
        end = slots.getLast().closing(),
        span = String.join("、", slots.stream().map(v -> v.opening() + "–" + v.closing()).toList());
    var first = day.atTime(LocalTime.parse(start));
    var t = now();
    checkState(first.isAfter(t), "已过预约时间");
    if (old == null) {
      checkState(
          total == number(d, "total", 0, 999999999)
              && upfront == number(d, "deposit", 0, 999999999)
              && id(d, "version") == n(j, "revision"),
          "项目或价格有变，请刷新");
      String phone = field(d, "phone", 16);
      if (!phone.matches("1[0-9]{10}")) throw new Problem("请填 11 位手机号");
      int limit = n(j, "charsmax");
      var deadline = t.plusMinutes(n(p, "minutes"));
      String state = upfront > 0 ? "待支付" : n(j, "approval") == 1 ? "待审核" : "待到场";
      db.update(
          "insert into booking(customer,actor,project,device,day,opening,closing,span,machine,room,title,charge,total,deposit,contact,phone,parking,agent,question,memo,state,code,approval,cancelmin,fixedback,created,updated,expires)values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
          c,
          u.id(),
          project,
          j.get("device"),
          day,
          start,
          end,
          span,
          j.get("machine"),
          j.get("room"),
          j.get("title"),
          j.get("charge"),
          total,
          upfront,
          field(d, "contact", 32),
          phone,
          optional(d, "parking", 40),
          optional(d, "agent", 32),
          j.get("question"),
          n(j, "mandatory") == 1 ? field(d, "memo", limit) : optional(d, "memo", limit),
          state,
          code(),
          j.get("approval"),
          p.get("cancelmin"),
          p.get("fixedback"),
          t,
          t,
          deadline.isBefore(first) ? deadline : first);
      i = last();
    } else {
      checkState(
          amount(old, "total") == total
              && amount(old, "deposit") == upfront
              && n(j, "device") == n(old, "device")
              && s(old, "charge").equals(j.get("charge")),
          "改期须同设备同价");
      db.update(
          "update booking set day=?,opening=?,closing=?,span=?,code=?,reminded=0,updated=?,revision=revision+1 where id=?",
          day,
          start,
          end,
          span,
          code(),
          t,
          i);
      db.update("delete from segment where booking=?", i);
    }
    for (var v : slots)
      db.update(
          "insert into segment values(?,?,?,?,?)",
          i,
          v.opening(),
          v.closing(),
          v.price(),
          v.capacity());
    notifyOrder(i, old == null ? "新增预约" : "已改期");
    return i;
  }

  void post(
      int customer,
      int actor,
      Integer booking,
      String op,
      long delta,
      int points,
      int passes,
      long cash,
      String memo) {
    var a = one("select * from account where id=?", customer);
    long balance = check(amount(a, "balance") + delta, "储值");
    check(amount(a, "points") + points, "积分");
    check(amount(a, "passes") + passes, "次卡");
    db.update(
        "update account set balance=?,points=points+?,passes=passes+? where id=?",
        balance,
        points,
        passes,
        customer);
    db.update(
        "insert into ledger(customer,actor,booking,operation,delta,balance,points,passes,cash,created,memo) values(?,?,?,?,?,?,?,?,?,?,?)",
        customer,
        actor,
        booking,
        op,
        delta,
        balance,
        points,
        passes,
        cash,
        now(),
        memo);
  }

  String code() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
  }

  void notifyOrder(int i, String event) {
    var b = one("select * from booking where id=?", i);
    String text =
        event
            + " #"
            + i
            + " · "
            + b.get("title")
            + " · "
            + b.get("day")
            + " "
            + b.get("span")
            + " · "
            + b.get("state");
    tell(n(b, "customer"), text);
    tell(0, text);
  }

  void handle(User u, Map<String, String> d, Map<String, Object> p, String op, int i) {
    var b = one("select * from booking where id=?", i);
    int c = n(b, "customer");
    boolean self = u.customer(), staff = !self;
    u.require(staff || u.id() == c);
    revision(b, d);
    String st = s(b, "state");
    var t = now();
    var day = date(s(b, "day"));
    var start = day.atTime(LocalTime.parse(s(b, "opening")));
    var end = day.atTime(LocalTime.parse(s(b, "closing")));
    var due = amount(b, "deposit");
    var paid = amount(b, "paid");
    int pass = n(b, "usedpass"), pts = n(b, "usedpoints");
    if (st.equals("待支付"))
      checkState(t.isBefore(((java.sql.Timestamp) b.get("expires")).toLocalDateTime()), "已超过支付时限");
    String next;
    switch (op) {
      case "支付" -> {
        u.require(self);
        checkState(st.equals("待支付"), "无需支付");
        eligible(member(c), one("select minimum from project where id=?", b.get("project")));
        int points = number(d, "points", 0, 999999999), card = flag(d, "usedpass");
        checkState(points <= due && (points == 0 || card == 0), "请核对积分或次卡");
        post(c, u.id(), i, "支付", card == 1 ? 0 : points - due, -points, -card, 0, s(b, "charge"));
        db.update(
            "update booking set paid=deposit,usedpoints=?,usedpass=? where id=?", points, card, i);
        next = n(b, "approval") == 1 ? "待审核" : "待到场";
      }
      case "通过" -> {
        u.require(staff);
        checkState(st.equals("待审核") && t.isBefore(end), "无法审核");
        next = "待到场";
      }
      case "改期" -> {
        u.require(u.admin() || self);
        checkState(
            st.equals("待到场") && t.isBefore(start.minusMinutes(self ? n(b, "cancelmin") : 0)),
            "已过改期时间");
        reserve(u, d, p, b);
        return;
      }
      case "取消预约", "驳回" -> {
        boolean reject = op.equals("驳回");
        u.require(reject ? staff : self || u.admin());
        checkState(
            reject ? st.equals("待审核") : Set.of("待支付", "待审核", "待到场").contains(st), "当前不可取消或驳回");
        if (self && !st.equals("待支付"))
          checkState(t.isBefore(start.minusMinutes(n(b, "cancelmin"))), "已超过取消时限");
        if (paid > 0) {
          long back =
              self && pass == 0 && amount(b, "fixedback") > 0
                  ? Math.min(amount(b, "fixedback"), paid)
                  : paid;
          int restore = (int) Math.min(pts, back);
          post(c, u.id(), i, "退款", pass == 1 ? 0 : back - restore, restore, pass, 0, op);
          db.update("update booking set returned=? where id=?", back, i);
        }
        next = reject ? "已驳回" : "已取消";
      }
      case "到场核销" -> {
        u.require(staff);
        checkState(
            st.equals("待到场") && !t.isBefore(start.minusMinutes(30)) && t.isBefore(end), "不在核销时间内");
        checkState(s(b, "code").equals(field(d, "code", 12)), "预约码错误");
        long tail = amount(b, "total") - paid;
        checkState(price(d, "cash") == tail, "尾款不符");
        if (tail > 0) post(c, u.id(), i, "尾款", 0, 0, 0, tail, "现场登记");
        db.update("update booking set arrival=? where id=?", t, i);
        next = "使用中";
      }
      case "完成使用" -> {
        u.require(staff);
        checkState(st.equals("使用中"), "未开始使用");
        db.update("update booking set finished=? where id=?", t, i);
        next = "已完成";
      }
      case "爽约" -> {
        u.require(staff);
        checkState(st.equals("待到场") && !t.isBefore(end), "时段未结束");
        int limit = n(p, "penalty");
        if (limit > 0
            && (count("select count(*) from booking where customer=? and state='爽约'", c) + 1)
                    % limit
                == 0)
          db.update(
              "update account set banned=greatest(coalesce(banned,?),?) where id=?",
              day,
              t.toLocalDate().plusDays(n(p, "daysban")),
              c);
        next = "爽约";
      }
      default -> throw new Problem("操作无效");
    }
    db.update("update booking set state=?,updated=?,revision=revision+1 where id=?", next, t, i);
    notifyOrder(i, op);
  }

  @Transactional
  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 15000)
  public void tick() {
    lock();
    var t = now();
    for (int i :
        db.queryForList(
            "select id from booking where state='待支付' and expires<=? limit 200",
            Integer.class,
            t)) {
      db.update("update booking set state='已超时',updated=?,revision=revision+1 where id=?", t, i);
      notifyOrder(i, "时段释放");
      audit("系统", "超时释放", "ID " + i, "成功");
    }
    for (int i :
        db.queryForList(
            "select id from booking where state='待到场' and day=? and reminded=0 limit 200",
            Integer.class,
            t.toLocalDate().plusDays(1))) {
      db.update("update booking set reminded=1 where id=?", i);
      notifyOrder(i, "明日使用提醒");
      audit("系统", "前日提醒", "ID " + i, "成功");
    }
  }
}
