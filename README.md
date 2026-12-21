# Smart Gym Management System

Single-gym management app with **automatic membership expiry notifications**.
Backend: Java 17 + Spring Boot 3 + MongoDB. Frontend: plain HTML, CSS and JavaScript (served by Spring Boot, no build step).

## Run it

You need **JDK 17+**, **Maven**, and **MongoDB** running on `localhost:27017`.

```bash
# 1. MongoDB (skip if you already have it; this uses Docker)
docker run -d --name gym-mongo -p 27017:27017 mongo:7

# 2. Start the app
mvn spring-boot:run

# 3. Open the app
http://localhost:8080
```

On first start the app creates the database `smartgym`, three default plans (Monthly ₹1000, Quarterly ₹2700, Yearly ₹9600 - edit them under *Membership Plans*) and the notification settings.

Use a different MongoDB with `MONGODB_URI=mongodb://host:27017/smartgym mvn spring-boot:run`. Open the folder in VS Code with the Java Extension Pack to run `SmartGymApplication` directly.

## Render deployment

This Git repository root is the `smart-gym` application directory. It includes
[render.yaml](render.yaml) and [Dockerfile](Dockerfile).

1. Host MongoDB outside Render, preferably MongoDB Atlas or another reachable managed MongoDB service.
2. In Render, create a Blueprint from the repository or create a Docker Web Service with:
   - repository root: repository root (the directory containing `pom.xml`)
   - Dockerfile path: `Dockerfile`
   - Docker context: `.`
3. Set `MONGODB_URI` to the full MongoDB connection string, for example
   `mongodb+srv://USER:PASSWORD@cluster-host/smartgym?retryWrites=true&w=majority`.
4. Keep `SMARTGYM_SESSION_SECURE=true` for Render HTTPS.
5. Set a strong `SMARTGYM_SETUP_TOKEN` for first-admin creation, then remove/rotate it after setup.
6. Deploy. Render supplies `PORT`; the application uses it through `server.port=${PORT:8080}`.

The application will not start correctly with an unreachable or placeholder `MONGODB_URI`. Render deployment
requires MongoDB network access from Render and a valid database user/password. Do not commit credentials.

## First administrator setup

The application does not contain a default password. Set a strong, temporary setup token before the first
local start:

```powershell
$env:MONGODB_URI="mongodb://localhost:27017/smartgym"
$env:SMARTGYM_SETUP_TOKEN="<generate-a-random-secret>"
mvn spring-boot:run
```

Open `http://localhost:8080/login.html`. Because no administrator exists, the page shows first-admin setup.
Enter the setup token and choose an admin username and a password of at least 12 characters. Remove
`SMARTGYM_SETUP_TOKEN` after setup (or leave it unset/rotated) so the setup endpoint cannot be enabled
again. Sign in from the login page.

For a local-only HTTP session, the default is appropriate. For HTTPS deployments, set
`SMARTGYM_SESSION_SECURE=true`. Never commit setup tokens or passwords.

## What is included (in your priority order)

| # | Module | Where |
|---|--------|-------|
| 1 | Backend + database setup | `SmartGymApplication`, `model/`, `repository/`, `application.properties` |
| 2 | Member management (register, edit, deactivate, delete, history) | `MemberService`, `MemberController` |
| 3 | Membership plans + renewal | `MembershipService`, `MembershipController` |
| 4 | Payments, pending fees, receipts | `PaymentService`, `PaymentController` |
| 5 | Attendance (check-in / check-out) | `AttendanceService`, `AttendanceController` |
| 6 | **Expiry notification system** | `NotificationService`, `WhatsAppService` |
| 7 | Admin dashboard | `DashboardController`, `static/js/app.js` |
| 8 | Trainers, workouts, reports | `TrainerController`, `WorkoutController`, `ReportController` |

MongoDB collections: `members`, `memberships`, `membership_plans`, `attendance`, `payments`, `trainers`, `workout_plans`, `notifications`, `notification_settings`.

## How the expiry notifications work

When a plan is bought or renewed, four alerts are scheduled for **both the member and the manager**. For a membership whose last valid day is 22 December:

| Date | Stage | What happens |
|------|-------|--------------|
| 20 Dec | Reminder (T-2) | Notify member and manager |
| 22 Dec | Expiry day | Notify both: expires today |
| 23 Dec | Expired | Membership is marked `EXPIRED` automatically, notify both |
| 26 Dec | Follow-up | One last renewal reminder (only if not renewed) |

* The job runs every day at 8:00 (`gym.notifications.cron`, timezone `gym.timezone`, default `Asia/Kolkata`) and once at startup, so nothing is missed if the app was off.
* **Renewing cancels all pending reminders** of that member. Renewing early starts the new period the day after the current one ends.
* The "2 days before" and "4 days after" values can be changed under *Notifications → Settings* (applies to memberships created afterwards).
* A membership's last valid day = start date + plan months − 1 day (a monthly plan starting 23 Nov is valid through 22 Dec).
* **In-app**: shown in the Notifications page and the bell icon. The Notifications page also has *Run notification check now* for testing, and a *Scheduled* list showing what will go out next.

### Turning on WhatsApp (phase 2)

1. Create a WhatsApp Business app in Meta for Developers and note the **Phone number ID** and an **access token**.
2. Start the app with the credentials:
   ```bash
   WHATSAPP_ENABLED=true WHATSAPP_PHONE_NUMBER_ID=123456 WHATSAPP_ACCESS_TOKEN=EAAG... mvn spring-boot:run
   ```
3. In *Notifications → Settings* enter the manager's number and tick **Also send via WhatsApp**.

Each notification records its WhatsApp result (`SENT`, `FAILED`, `SKIPPED`). Note that Meta only allows free-text messages to people who messaged you in the last 24 hours; for reminders you will need to create **approved message templates** and switch `WhatsAppService.send` from a `text` payload to a `template` payload.

## REST API (for Postman)

| Area | Endpoints |
|------|-----------|
| Members | `GET/POST /api/members`, `GET/PUT/DELETE /api/members/{id}`, `POST /api/members/{id}/deactivate`, `/activate`, `GET /api/members/{id}/memberships` |
| Plans | `GET/POST /api/plans`, `PUT /api/plans/{id}`, `POST /api/plans/{id}/toggle` |
| Memberships | `POST /api/memberships` (`{memberId, planId, startDate?, amountPaid?, method?}`), `POST /api/memberships/{id}/cancel` |
| Payments | `GET/POST /api/payments` (`?memberId=&status=`), `POST /api/payments/{id}/pay`, `GET /api/payments/{id}/receipt` |
| Attendance | `POST /api/attendance/check-in`, `/check-out` (`{memberId}`), `GET /api/attendance?date=`, `GET /api/attendance/member/{id}` |
| Trainers | `GET/POST /api/trainers`, `PUT/DELETE /api/trainers/{id}`, `GET /api/trainers/{id}/members`, `POST /api/trainers/{id}/assign/{memberId}` |
| Workouts | `GET/POST /api/workouts`, `PUT/DELETE /api/workouts/{id}` |
| Notifications | `GET /api/notifications`, `/unread-count`, `/upcoming`, `POST /{id}/read`, `/read-all`, `POST /api/notifications/run?date=`, `GET/PUT /api/notification-settings` |
| Dashboard / reports | `GET /api/dashboard`, `/api/reports/revenue`, `/attendance`, `/membership-growth`, `/expired` |

Quick test:

```bash
curl -X POST localhost:8080/api/members -H 'Content-Type: application/json' \
     -d '{"name":"Arun Kumar","phone":"9876543210"}'
```

## Notes and next steps

* There is **no login yet** - anyone who can reach the server can use it. Add Spring Security (admin login) before putting it on the internet.
* Models use public fields to keep the code easy to read. Money is stored as `double` (fine for a small gym; switch to `BigDecimal`/paise for accounting-grade precision).
* Pending fees are paid in full (`Mark paid`); there are no partial instalments yet.
* Multi-gym later: add a `gymId` to every collection and to the settings document.
