# ExamNest — Buy & Sell Exam Books (Java + Spring Boot + MySQL)

ExamNest is a modern, responsive college marketplace web application for buying and selling pre-owned exam preparation books. It features a complete HTML/CSS/JavaScript UI, a Spring Boot REST backend, JDBC connectivity, and MySQL.

---

## 🚀 Quick Start (Easiest Way to Run)

### 1. Database Setup
Make sure MySQL is running, then run `database/setup-database.sql` in MySQL Workbench or terminal:
```sql
CREATE DATABASE IF NOT EXISTS examnest;
CREATE USER IF NOT EXISTS 'examnest_user'@'localhost' IDENTIFIED BY 'pass';
GRANT ALL PRIVILEGES ON examnest.* TO 'examnest_user'@'localhost';
FLUSH PRIVILEGES;
```
*(The default application credentials are `examnest_user` / `pass` on port `3306` or `3307`).*

### 2. Start Application
Simply double-click:
- **`start.bat`** (Windows)

Or run in PowerShell:
```powershell
.\start.ps1
```

Or via Maven:
```bash
./mvnw spring-boot:run
```
*(or `java -jar target/examnest-1.0.0.jar`)*

The server will start at **http://localhost:8080** and automatically create the tables and seed 500 initial sample books!

---

## 🌐 Web Pages & Routes

- **Home / Book Catalogue**: [http://localhost:8080/](http://localhost:8080/)
- **Register**: [http://localhost:8080/register.html](http://localhost:8080/register.html)
- **Login**: [http://localhost:8080/login.html](http://localhost:8080/login.html)
- **Student Dashboard**: [http://localhost:8080/dashboard.html](http://localhost:8080/dashboard.html)
- **Transactions**: [http://localhost:8080/transactions.html](http://localhost:8080/transactions.html)
- **Admin Dashboard**: [http://localhost:8080/admin.html](http://localhost:8080/admin.html)

---

## 🔑 Demo Credentials

| Role | Email | Password |
| :--- | :--- | :--- |
| **Admin** | `admin@examnest.com` | `Admin@123` |
| **Demo Seller** | `demo.priya@examnest.local` | `DemoSeller@123` |
| **Demo Seller** | `demo.arun@examnest.local` | `DemoSeller@123` |
| **Demo Seller** | `demo.meera@examnest.local` | `DemoSeller@123` |
| **Demo Seller** | `demo.karthik@examnest.local` | `DemoSeller@123` |

---

## 🛠️ Requirements & Technical Stack

- **Backend**: Java 17+, Spring Boot 3.4.4 (REST, Security Crypto, JDBC)
- **Database**: MySQL 8.0+
- **Build Tool**: Maven 3.9+ / Maven Wrapper included (`mvnw`, `mvnw.cmd`)
- **Frontend**: Responsive HTML5, CSS3, Vanilla ES6+ JavaScript
- **Pre-built Archive**: Includes standalone executable `target/examnest-1.0.0.jar`

---

## ⚙️ Configuration & Environment Variables

The application reads database settings from environment variables if set:
- `DB_URL` (default: `jdbc:mysql://localhost:3306/examnest?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC`)
- `DB_USERNAME` (default: `examnest_user`)
- `DB_PASSWORD` (default: `pass`)
- `SERVER_PORT` (default: `8080`)

---

## 👥 Roles and Permissions

- **Student account:** Buy and sell books using the same account. Students can edit/remove/restore only listings they own, view only their own purchases, and view sale orders that belong to their own listings.
- **Admin account:** Dedicated moderation dashboard to view summary metrics, activate/deactivate student accounts, remove/restore listings, review orders, and inspect audit logs.
- Security boundaries are strictly validated on the Java backend.

---

## 📦 Project Structure

```
ExamNest/
├── .mvn/wrapper/                 # Maven wrapper binaries & config
├── database/
│   ├── setup-database.sql        # Database & user creation script
│   └── manual-schema.sql         # Standalone SQL schema
├── src/
│   └── main/
│       ├── java/com/examnest/
│       │   ├── ApiController.java        # REST API endpoints
│       │   ├── ApiExceptionHandler.java  # Global error handling
│       │   ├── DataSeeder.java           # DB migrations & 500-book seeder
│       │   └── ExamNestApplication.java  # Spring Boot main class
│       └── resources/
│           ├── static/                   # Web UI (HTML, CSS, JS)
│           ├── application.properties    # App configuration
│           └── schema.sql                # Auto-executed schema
├── target/
│   └── examnest-1.0.0.jar        # Pre-compiled executable JAR
├── mvnw / mvnw.cmd               # Maven wrapper scripts
├── pom.xml                       # Maven dependencies & build setup
├── start.bat                     # 1-click Windows starter
├── start.ps1                     # PowerShell starter script
└── README.md                     # Documentation
```
