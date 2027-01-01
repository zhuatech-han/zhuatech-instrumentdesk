[中文](README.md) | [English](README.en.md)

# InstrumentDesk · Shared instrument booking

Several lab projects can share the same microscope. Members select one or more time slots, see their discounted rate and pay a deposit or the full amount. Staff validate a booking code at arrival and review usage by date, project or slot.

[ZhuaTech · 上海如静知华信息科技有限公司](https://www.zhuatech.cn/) · v1.0.0 · [Operations guide in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

**Licensing and custom development** · WeChat zhuatech and zhuatech2 · [QR codes](#support-and-terms) · [han@zhuatech.cn](mailto:han@zhuatech.cn)

![Select multiple time slots](docs/images/menu-1440.png)

## Run locally

Use Node.js 24.19+ and Docker Compose v2. The stack includes Vue 3, Wind, Spring Boot 4, Java 21, Flyway and MySQL 8.4.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

Open the [staff console](http://127.0.0.1:4440/admin.html) as admin with the generated ADMIN_PASSWORD from the private .env file. Change the password, then add a device, a project and a member. Open [member booking](http://127.0.0.1:4440/) in a separate session. The database starts empty. Use HTTPS and secure cookies before exposing this loopback deployment.

## Scope

- Shared device limits, per-slot and daily quotas, maintenance windows, holidays, member tiers, frequency limits and no-show penalties.
- Free use, a deposit per booking or full payment. Weekend rates and time surcharges are configurable. Credits, points, passes and refunds use an internal ledger. Staff record the remaining payment in person.
- Staff entry, optional approval, hold expiry, same-price rescheduling, in-app reminders, QR display, manual check-in, usage records and XLSX exports.
- Single backend instance with a Chinese interface. No external payments, messaging, access control or scanner integration. Usage reflects booked minutes for checked-in reservations. All screenshots use synthetic data.
- Run [API tests](test/integration.js) and [browser tests](test/browser.js) only against an empty disposable stack. Stop writes before backup. Restore into a separate, empty database and sign in with the original account.

## Screenshots

![Bookings](docs/images/orders-1440.png)

![Device register](docs/images/devices.png)

![Project rates](docs/images/projects.png)

![Closures and exceptions](docs/images/pauses.png)

![Booking limits](docs/images/policy.png)

![Members](docs/images/accounts.png)

![Ledger](docs/images/ledger.png)

![Usage](docs/images/stats.png)

![Utilization by slot](docs/images/segments.png)

![Member frequency](docs/images/rank.png)

![Inbox](docs/images/notices.png)

![Audit trail](docs/images/audit.png)

![Mobile booking](docs/images/menu-390.png)

![Sample details](docs/images/fill.png)

![Redeeming points](docs/images/pay.png)

![Member history](docs/images/mine.png)

![Operator console](docs/images/operator.png)

![Mobile project editor](docs/images/projects-edit.png)

![Mobile administration](docs/images/orders-390.png)

## Support and terms

Include versions, steps and sanitized screenshots in [issues](https://github.com/zhuatech-han/zhuatech-instrumentdesk/issues). Include regression tests with contributions. Report security concerns privately to [han@zhuatech.cn](mailto:han@zhuatech.cn).

The source is available for personal study, technical research and non-commercial exchange. Commercial use, enterprise deployment and custom development require prior written authorization. Provided as is without warranty under the [ZhuaTech Non-Commercial Source License](LICENSE). [Third-party terms](vendor/README.md) remain in effect. Design process adapted from [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).


| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
