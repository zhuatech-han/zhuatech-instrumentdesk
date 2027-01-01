package cn.zhuatech.instrumentdesk;

import static cn.zhuatech.instrumentdesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-InstrumentDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (u.customer() != "customer".equals(data.get("mode"))) throw new Problem(403, "请使用对应的登录入口");
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r,
      @RequestHeader(value = "X-InstrumentDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    var u = current(r);
    return Map.of("user", u, "today", now().toLocalDate());
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-InstrumentDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    var u = current(r);
    try {
      Object answer = book.command(u, data);
      if ("改密".equals(data.get("op"))) r.getSession().invalidate();
      return answer;
    } catch (Problem | DataAccessException e) {
      String op = Objects.toString(data.get("op"), "");
      book.audit(
          u.login(),
          Book.OPS.contains(op) ? op : "请求",
          Objects.toString(data.get("id"), "").matches("[0-9]{1,9}") ? "ID " + data.get("id") : "—",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "名称、账号或交易已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  @GetMapping("/menu")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object menu(
      HttpServletRequest r,
      @RequestParam String day,
      @RequestParam(defaultValue = "0") int project,
      @RequestParam(defaultValue = "") String login) {
    var u = current(r);
    u.require(u.admin() || u.customer());
    var list = db.queryForList(Book.PROJECT + " where p.enabled=1 and d.state='开放' order by p.id");
    var res = new LinkedHashMap<String, Object>();
    res.put("today", now().toLocalDate());
    res.put("projects", list);
    if (u.admin()) res.put("devices", db.queryForList("select id,machine from device order by id"));
    if (list.isEmpty()) return res;
    var j =
        list.stream().filter(h -> Book.n(h, "id") == project).findFirst().orElse(list.getFirst());
    int c =
        u.customer()
            ? u.id()
            : login.isBlank()
                ? 0
                : Book.n(
                    book.one("select id from account where kind='customer' and login=?", login),
                    "id");
    Map<String, Object> a = c == 0 ? Map.of("id", 0, "grade", "普通") : book.member(c);
    if (u.customer()) res.put("wallet", a);
    res.put("project", j.get("id"));
    res.put("slots", book.availability(j, a, Book.date(day), 0));
    if (c > 0)
      try {
        Book.eligible(a, j);
      } catch (Problem e) {
        res.put("limit", e.getMessage());
      }
    return res;
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "") String day,
      @RequestParam(defaultValue = "月") String period,
      @RequestParam(defaultValue = "") String max,
      @RequestParam(defaultValue = "false") boolean export) {
    User u = current(r);
    u.require(
        u.admin()
            || Set.of("orders", "notices").contains(kind)
            || u.customer() && kind.equals("ledger")
            || !u.customer() && kind.equals("stats"));
    if (export) u.require(u.admin() && Set.of("rank", "stats", "ledger", "orders").contains(kind));
    if (page < 1 || q.length() > 60) throw new Problem("查询条件无效");
    var args = new ArrayList<Object>();
    String sql, search, sort = "id desc";
    String summary = "count(*) total";
    switch (kind) {
      case "devices" -> {
        sql = "select * from device";
        search = "concat_ws(' ',machine,model,room)";
      }
      case "projects" -> {
        sql = Book.PROJECT.replace("select p.*", "select p.*,if(p.enabled,'启用','暂停') state");
        search = "concat_ws(' ',machine,title,category)";
      }
      case "pauses" -> {
        sql =
            "select e.*,d.machine,if(e.enabled,'启用','暂停') state from exception_slot e join device d on e.device=d.id";
        search = "concat_ws(' ',machine,pattern,reason)";
      }
      case "policy" -> {
        sql = "select * from policy";
        search = "id";
      }
      case "accounts" -> {
        sql =
            "select id,label,login,kind,grade,balance,points,passes,blocked,enabled,banned,revision,if(enabled,if(blocked or banned>=?,'受限','启用'),'冻结') state from account where kind<>'admin'";
        args.add(now().toLocalDate());
        search = "concat_ws(' ',login,label)";
      }
      case "orders" -> {
        var t = now();
        args.add(t);
        args.add(t);
        args.add(t);
        args.add(t);
        var timing =
            ",if(? >= timestamp(b.day,b.opening)-interval 30 minute and ? < timestamp(b.day,b.closing),1,0) canCheck,if(? >= timestamp(b.day,b.closing),1,0) ended,if(? < timestamp(b.day,b.opening)-interval "
                + (u.customer() ? "b.cancelmin" : "0")
                + " minute,1,0) canMove";

        sql =
            "select b.id,b.title,b.machine,b.room,b.day,b.span,b.state,b.contact,b.phone,b.parking,b.agent,b.question,b.memo,b.charge,b.total,b.deposit,b.paid,b.usedpoints,b.usedpass,b.returned,if(b.state in ('待到场','待审核'),b.total-b.paid,0) tail,b.cancelmin,b.fixedback,b.created,b.updated,b.arrival,b.finished,b.revision,if(b.state='待支付',b.expires,null) expires"
                + timing
                + (u.customer()
                    ? ",if(b.state='待到场',b.code,null) code"
                    : ",a.login,a.label,staff.label createdby")
                + " from booking b join account a on b.customer=a.id join account staff on b.actor=staff.id"
                + (u.customer() ? " where b.customer=" + u.id() : "");
        search =
            "concat_ws(' ',id,machine,title,contact,phone"
                + (u.customer() ? "" : ",login,label")
                + ")";
      }
      case "notices" -> {
        sql =
            "select id,content,created,date(created) day from notice where recipient="
                + (!u.customer() ? 0 : u.id());
        search = "content";
      }
      case "audit" -> {
        sql = "select id,event,actor,target,result state,created,date(created) day from audit";
        search = "concat_ws(' ',event,actor,target)";
      }
      case "ledger" -> {
        sql =
            "select l.id,a.label,a.login,l.operation state,l.delta,l.balance,l.points,l.passes,l.cash,l.booking,l.memo,l.created,date(l.created) day from ledger l join account a on a.id=l.customer"
                + (u.admin() ? "" : " where l.customer=" + u.id());
        search = "concat_ws(' ',label,login,booking,memo)";
        summary += ",sum(delta) net,sum(cash) cash,sum(points) points,sum(passes) passes";
      }
      case "rank", "stats" -> {
        var dt = day.isBlank() ? now().toLocalDate() : Book.date(day);
        day = "";
        var start =
            switch (period) {
              case "年" -> dt.withDayOfYear(1);
              case "月" -> dt.withDayOfMonth(1);
              case "日", "时段" -> dt;
              default -> throw new Problem("统计周期无效");
            };
        var end =
            switch (period) {
              case "年" -> start.plusYears(1);
              case "月" -> start.plusMonths(1);
              default -> start.plusDays(1);
            };
        args.add(start);
        args.add(end);
        String totals =
            "count(b.id) orders,coalesce(sum(b.state='已完成'),0) done,coalesce(sum(b.state='爽约'),0) missed,coalesce(sum(b.paid),0) prepaid,coalesce(sum(if(b.arrival is null,0,b.total-b.paid)),0) cash";
        String accepted = "b.day>=? and b.day<? and b.state in ('待到场','使用中','已完成','爽约')";
        if (kind.equals("rank")) {
          sql =
              "select a.id,a.login,a.label,"
                  + totals
                  + " from account a left join booking b on a.id=b.customer and "
                  + accepted
                  + " where a.kind='customer' group by a.id,a.login,a.label";
          search = "concat_ws(' ',login,label)";
        } else {
          if (period.equals("时段")) {
            sql =
                "select min(b.id) id,b.title,b.machine,b.day,concat(g.opening,'–',g.closing) span,count(*) orders,sum(b.state='已完成') done,sum(b.state='爽约') missed,sum(b.arrival is not null) checked,round(100*sum(b.arrival is not null)/max(g.capacity),1) utilization from booking b join segment g on g.booking=b.id where "
                    + accepted
                    + " group by b.project,b.machine,b.title,b.day,g.opening,g.closing";
          } else {
            sql =
                "select min(b.id) id,b.title,b.machine,"
                    + totals
                    + ",sum(if(b.arrival is null,0,g.duration)) usedminutes from booking b join (select booking,sum((time_to_sec(closing)-time_to_sec(opening)) div 60) duration from segment group by booking) g on g.booking=b.id where "
                    + accepted
                    + " group by b.project,b.machine,b.title";
          }
          search = "concat_ws(' ',title,machine)";
        }
        sort = "orders desc,id";
      }
      default -> throw new Problem("未知列表");
    }
    String from = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      from += " and locate(?," + search + ")>0";
      args.add(q);
    }
    if (!day.isBlank()) {
      if (!Set.of("orders", "audit", "notices", "pauses", "ledger").contains(kind))
        throw new Problem("无日期筛选");
      from += " and day=?";
      args.add(Book.date(day));
    }
    if (kind.equals("rank") && !max.isBlank()) {
      from += " and orders<=?";
      args.add(Book.number(Map.of("max", max), "max", 0, 999999));
    }
    if (!state.isBlank()) {
      if (!Set.of("orders", "devices", "projects", "pauses", "accounts", "audit", "ledger")
          .contains(kind)) throw new Problem("无状态筛选");
      from += " and state=?";
      args.add(state);
    }
    var totals = db.queryForMap("select " + summary + from, args.toArray());
    int total = Book.n(totals, "total");
    page = Math.min(page, Math.max(1, (total + 9) / 10));
    if (export) {
      if (total > 10000) throw new Problem("请将结果筛选到一万行以内");
      return localize(db.queryForList("select *" + from + " order by " + sort, args.toArray()));
    }
    args.add((page - 1) * 10);
    return Map.of(
        "rows",
        localize(
            db.queryForList(
                "select *" + from + " order by " + sort + " limit 10 offset ?", args.toArray())),
        "summary",
        totals,
        "page",
        page);
  }

  private static List<Map<String, Object>> localize(List<Map<String, Object>> rows) {
    for (var row : rows)
      row.replaceAll(
          (key, v) ->
              v instanceof java.sql.Date d
                  ? d.toLocalDate()
                  : v instanceof java.sql.Timestamp t ? t.toLocalDateTime() : v);
    return rows;
  }
}
