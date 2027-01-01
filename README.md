[中文](README.md) | [English](README.en.md)

# InstrumentDesk · 知华设备仪器预约系统

实验室用同一台显微镜开设多个项目，会员可以一次选几个时段。系统逐段核对设备余量和项目名额，显示会员价与本单应付。现场人员凭预约码核销，管理员按日期、项目或时段核对使用记录。

[知华科技（上海如静知华信息科技有限公司）](https://www.zhuatech.cn/) · v1.0.0 · [部署与操作手册](docs/operations.md) · [非商用许可](LICENSE)

**商业授权与定制开发**　微信 zhuatech、zhuatech2 · [双微信二维码](#授权与联系) · [han@zhuatech.cn](mailto:han@zhuatech.cn)

![多时段预约](docs/images/menu-1440.png)

## 快速部署

Node.js 24.19+、Docker Compose v2。应用使用 Vue 3、Wind、Spring Boot 4、Java 21、Flyway 和 MySQL 8.4。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
```

[管理与核销](http://127.0.0.1:4440/admin.html) · [会员预约](http://127.0.0.1:4440/)

用 admin 和私有 .env 中生成的 ADMIN_PASSWORD 首次登录并改密。安装为空库，先建设备、预约项目和会员。默认仅绑定本机。公网部署须自行配置 HTTPS 和安全 Cookie。

## 业务边界

- 设备共享台数、项目每段及每日名额共同限量。支持临时维护、每周停约、节假日调休、等级限制、限次与爽约处罚。
- 按次、定金、免费三种方式。平日、周末和加价时段可分开设置。储值、积分、次卡、退款使用内部账本，尾款由现场登记。
- 支持后台代录、可选审核、超时释放、同价改期、前日站内提醒、二维码展示、文本核销、明细与 XLSX 导出。
- 独立单实例部署。未连接微信、短信、银行、外部支付退款、门禁或扫码硬件。核销机时按预约时长统计。截图为隔离环境中的虚拟测试数据。
- [接口测试](test/integration.js)和[浏览器测试](test/browser.js)仅限一次性空库。备份恢复及测试命令见[手册](docs/operations.md)。

## 实测界面

![预约记录](docs/images/orders-1440.png)

![设备台账](docs/images/devices.png)

![预约项目](docs/images/projects.png)

![停约与调休](docs/images/pauses.png)

![预约规则](docs/images/policy.png)

![账号与会员](docs/images/accounts.png)

![收支流水](docs/images/ledger.png)

![使用统计](docs/images/stats.png)

![时段汇总](docs/images/segments.png)

![会员频次](docs/images/rank.png)

![站内通知](docs/images/notices.png)

![操作日志](docs/images/audit.png)

![手机选时](docs/images/menu-390.png)

![预约信息](docs/images/fill.png)

![积分抵扣](docs/images/pay.png)

![会员记录](docs/images/mine.png)

![现场核销员](docs/images/operator.png)

![手机编辑项目](docs/images/projects-edit.png)

![手机管理](docs/images/orders-390.png)

## 授权与联系

[问题反馈](https://github.com/zhuatech-han/zhuatech-instrumentdesk/issues)请附版本、复现步骤和脱敏截图。贡献代码请附回归测试。安全问题请私下联系 [han@zhuatech.cn](mailto:han@zhuatech.cn)。

源码公开、非商业使用。软件按现状提供，使用条件及免责声明见 [LICENSE](LICENSE)，第三方版权与许可见 [Wind 资源说明](vendor/README.md)。界面设计流程参考 [unslop](https://github.com/heydamir/unslop)，Damir Sokolovsky（@heydamir），[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)。

本系统由知华科技（上海如静知华信息科技有限公司）提供公开源码学习版本，主要用于个人学习、技术研究与非商业交流。未经书面授权不得商用。企业信息化建设、中小企业数字化转型、中小企业 AI 转型、私有化部署、软件外包、软件项目外包、软件实施、FDE 外包、OPC 技术支持及深度定制开发，请访问知华科技官网 <https://www.zhuatech.cn/>，或添加微信 zhuatech、zhuatech2 咨询。

**商业授权或深度定制开发请联系知华科技**

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
