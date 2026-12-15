# 针库存管理系统 / Needle Inventory Management System

## 中文使用手册

### 1. 系统简介

本程序用于针库存、换针、报废、结算、资料及登录账户管理。数据保存在项目目录中的 SQLite 数据库 `accounts.db`。

- 程序入口：[src/App.java](src/App.java)
- Maven 配置：[pom.xml](pom.xml)
- 数据库：`accounts.db`
- 默认管理员：用户名 `test`，初始密码 `test`

首次登录后建议立即修改默认管理员密码。

### 2. 环境要求

- Java 8 或更高版本 JDK
- Maven 3.x
- 建议使用 JDK 8 运行，项目的源码和字节码目标均为 Java 8

项目可使用 JDK 25 编译，但会按 Java 8 兼容模式生成字节码。

### 3. 启动与打包

在项目目录执行：

```powershell
mvn clean compile
mvn clean package
java -jar target\hello-1.0-SNAPSHOT.jar
```

只运行程序可使用：

```powershell
mvn compile exec:java
```

打包前请关闭正在运行的程序实例。

### 4. 登录与账号权限

首次启动时会创建默认管理员账号：

- 用户名：`test`
- 密码：`test`
- 角色：管理员

管理员可以：

- 补仓入库、换针、报废、结算
- 查看及导出全部报表
- 管理仓库、针、员工资料
- 修改库存及删除库存
- 导入、修改和删除资料
- 添加、删除普通账号
- 修改任意账号密码
- 导入登录账号

普通换针员只能：

- 执行换针
- 查看库存、资料、换针报表、记录区
- 导出允许查看的数据
- 修改自己的登录密码

普通换针员不能补仓、报废、结算、修改资料、删除资料、导入资料或管理其他账号。

### 5. 主界面操作

主界面包含补仓入库、换针、报废、结算、库存报表、仓库资料、针资料、员工资料、今日/本周/本月换针、记录区、年度结转、登录账号和语言切换。

切换语言后，系统会自动回到换针功能，并将焦点放在二维码输入框。

底部状态栏左侧显示：

- 固定微信号：`WECHAT:yy136824586956`
- 当前登录账号
- 当前角色

底部状态栏右侧实时显示时间和最近操作。

### 6. 换针流程

换针必须按以下顺序操作：

1. 点击“换针”。
2. 扫描领针人工号。
3. 扫描针二维码。
4. 每次成功换针只处理一根针：
   - 好针仓减少 1 根
   - 坏针仓增加 1 根
   - 操作记录增加一条换针记录
5. 换针完成后立即进入下一个员工的换针流程。

员工二维码格式：

```text
员工工号
```

针二维码格式：

```text
针号
针号,针名
```

### 7. 补仓入库

管理员点击“补仓入库”，扫描针二维码，然后输入入库数量。

示例：

```text
N001
N001,普通缝纫针
```

入库数量必须是大于 0 的整数。入库后状态栏会显示针号、针名和数量。

### 8. 报废

管理员点击“报废”，扫描针二维码，然后输入报废数量。

报废数量不能超过坏针仓当前库存。报废会同时：

- 坏针仓减少指定数量
- 报废仓增加相同数量
- 操作记录增加一条报废记录

### 9. 结算与记录

结算功能会按针号生成结算快照，并计算：

- 好针出库
- 坏针入库
- 坏针出库
- 报废入库
- 是否结平

“记录区”显示全部操作记录，包括：

- 操作类型
- 操作时间
- 针号和针名
- 工号和姓名
- 数量
- 源库号和源库名
- 目标库号和目标库名
- 操作员

管理员可右键修改或删除操作记录，普通账号只能查看和导出。

### 10. 库存变动记录

在库存报表中右键可：

- 导入库存 CSV
- 修改库存
- 删除针库存
- 查看库存变动记录
- 导出库存变动记录 CSV

库存变动记录包含变动前、变动后数量、操作、针号、仓位、时间和操作员。

普通账号只可查看和导出，不能导入、修改或删除库存。

### 11. CSV 文件格式

#### 登录账号导入

管理员在“登录账号”中选择“CSV 导入”，格式为：

```csv
登录账号,密码,角色
admin01,密码123,管理员
operator01,密码456,普通换针员
```

也兼容英文表头：

```csv
username,password,role
admin01,密码123,admin
operator01,密码456,operator
```

- 已存在的账号会跳过。
- 密码会使用随机盐和 PBKDF2 安全存储，不以明文保存。
- 角色只能是管理员或普通换针员。

#### 库存报表导入

```csv
针号,针名,好针仓,坏针仓,报废仓
N001,普通缝纫针,10,3,1
N002,细针,20,0,2
```

数量必须是大于或等于 0 的整数。

#### 仓库、针、员工资料导入

仓库资料：

```csv
库号,库名
G,好针仓
B,坏针仓
S,报废仓
```

针资料：

```csv
针号,针名
N001,普通缝纫针
```

员工资料：

```csv
工号,姓名
E001,张三
```

### 12. 导出功能

系统支持导出：

- 今日换针记录
- 本周换针记录
- 本月换针记录
- 全部操作记录
- 库存变动记录
- 年度结转资料：
  - 仓库资料
  - 员工资料
  - 针资料
  - 库存报表
  - 登录账号

年度结转账号文件只导出登录账号和角色，不导出密码、哈希或盐值。

导出时选择保存位置和文件名，若未填写 `.csv` 后缀，程序会自动添加。

### 13. 数据库备份与恢复

备份时建议关闭程序，然后复制：

```text
accounts.db
```

恢复时将备份的 `accounts.db` 放回项目运行目录，并重新启动程序。

如果在不同年份继续使用，建议先执行年度结转并备份数据库及导出的 CSV 文件。

### 14. 常见问题

**无法登录：**

- 确认数据库是否存在。
- 确认用户名和密码正确。
- 首次使用可尝试默认管理员 `test / test`。

**换针提示库存不足：**

- 在好针仓补仓后再执行换针。

**报废提示库存不足：**

- 检查坏针仓库存是否足够。

**普通账号看不到管理功能：**

- 普通账号只能换针及查看、导出。需使用管理员账号登录。

---

## English User Manual

### 1. Overview

This application manages needle inventory, exchanges, scrap operations, settlements, master data, and login accounts. It stores data in a SQLite database named `accounts.db`.

- Application entry: [src/App.java](src/App.java)
- Maven configuration: [pom.xml](pom.xml)
- Database: `accounts.db`
- Default administrator: username `test`, password `test`

Change the default administrator password after the first login.

### 2. Requirements

- Java 8 or later JDK
- Maven 3.x
- Java 8-compatible runtime is recommended

The project is configured with `maven.compiler.source=8` and `maven.compiler.target=8`. It can be built with a newer JDK while producing Java 8-compatible bytecode.

### 3. Start and Package

Run in the project directory:

```powershell
mvn clean compile
mvn clean package
java -jar target\hello-1.0-SNAPSHOT.jar
```

Run directly through Maven:

```powershell
mvn compile exec:java
```

Close a running application instance before packaging.

### 4. Login and Permissions

The default administrator account is:

- Username: `test`
- Password: `test`
- Role: Administrator

Administrators can:

- Restock, exchange, scrap, and settle inventory
- View and export reports
- Manage warehouse, needle, and employee data
- Modify or delete inventory
- Import, modify, and delete master data
- Add and delete operator accounts
- Change passwords for all accounts
- Import account CSV files

Operators can:

- Exchange needles
- View inventory and reports
- Export permitted reports
- Change their own password

Operators cannot restock, scrap, settle, modify or delete master data, import data, or manage other accounts.

### 5. Main Screen

The main screen provides restock, exchange, scrap, settlement, inventory, warehouse, needle, employee, daily/weekly/monthly exchange reports, operation records, year-end rollover, account management, and language switching.

After switching languages, the application resets to the exchange function and moves focus to the QR input field.

The bottom status bar shows:

- Left: `WECHAT:yy136824586956`, account name, and role
- Right: current time and the latest operation

### 6. Needle Exchange

Exchange needles in this order:

1. Click **Exchange**.
2. Scan the employee ID.
3. Scan the needle QR code.
4. One exchange moves exactly one needle:
   - Good warehouse decreases by 1
   - Bad warehouse increases by 1
   - One exchange record is created
5. After success, the system immediately waits for the next employee.

Employee QR format:

```text
employeeCode
```

Needle QR formats:

```text
needleCode
needleCode,needleName
```

### 7. Restock

Administrators click **Restock**, scan a needle QR code, and enter a positive quantity.

The status bar displays the needle, optional needle name, and quantity.

### 8. Scrap

Administrators click **Scrap**, scan a needle QR code, and enter a positive quantity.

The quantity cannot exceed the bad-warehouse inventory.

Scrapping moves the quantity from bad warehouse to scrap warehouse and creates an operation record.

### 9. Settlement and Records

Settlement creates a snapshot per needle and reports:

- Good needles issued
- Bad needles received
- Bad needles issued
- Scrap needles received
- Balanced or not balanced

The **Records** area shows operation, timestamp, needle code/name, employee code/name, quantity, source warehouse, target warehouse, and operator.

Administrators can modify or delete operation records. Operators can view and export records.

### 10. Inventory Audit Records

Right-click an inventory row to:

- Import inventory CSV
- Modify inventory
- Delete needle inventory
- View inventory audit records
- Export inventory audit CSV

The audit record includes operation, needle, warehouse, quantity before/after, time, and operator.

Operators can view and export inventory audits but cannot import, modify, or delete inventory.

### 11. CSV Formats

#### Account Import

Use **Account Management > CSV Import**:

```csv
loginAccount,password,role
admin01,password123,admin
operator01,password456,operator
```

Chinese headers are also supported:

```csv
登录账号,密码,角色
admin01,password123,管理员
operator01,password456,普通换针员
```

- Existing usernames are skipped.
- Passwords are salted and hashed with PBKDF2.
- Roles are `管理员/admin` or `普通换针员/operator`.

#### Inventory Import

```csv
needleCode,needleName,good,bad,scrap
N001,Standard Needle,10,3,1
N002,Fine Needle,20,0,2
```

Quantities must be integers greater than or equal to zero.

#### Warehouse, Needle, and Employee Import

Warehouse:

```csv
warehouseCode,warehouseName
G,Good Warehouse
B,Bad Warehouse
S,Scrap Warehouse
```

Needle:

```csv
needleCode,needleName
N001,Standard Needle
```

Employee:

```csv
employeeCode,employeeName
E001,John
```

### 12. Export

The application exports:

- Today’s exchange records
- This week’s exchange records
- This month’s exchange records
- All operation records
- Inventory audit records
- Year-end rollover files:
  - Warehouses
  - Employees
  - Needles
  - Inventory
  - Accounts

The exported account file contains only usernames and roles. Passwords, password hashes, and salts are not exported.

If the file name does not end in `.csv`, the application adds the extension automatically.

### 13. Backup and Restore

Close the application, then copy the database file:

```text
accounts.db
```

Restore it by placing the backup in the application working directory and restarting the program.

For annual rollover, back up both `accounts.db` and the exported CSV files.

### 14. Troubleshooting

**Cannot log in**

- Verify the username and password.
- Confirm `accounts.db` is available.
- First-time users can try `test / test`.

**Good inventory is insufficient**

- Restock the good warehouse before exchanging.

**Bad inventory is insufficient**

- Check bad-warehouse inventory before scrapping.

**Management operations are unavailable**

- Operators have restricted permissions; sign in with an administrator account.
