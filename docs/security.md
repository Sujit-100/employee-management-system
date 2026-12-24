# Security: login, tokens and roles

Every request must say who is asking. A user logs in once at auth-service and
gets a token (JWT). The token is sent with every request, and every service
checks it.

- **Authentication** answers "who are you?". If that fails: `401 Unauthorized`.
- **Authorization** answers "may you do this?". If that fails: `403 Forbidden`.

## Flow

```
1. Login
   user --email + password--> gateway --> auth-service   checks the password hash
   user <------ token ------- gateway <-- auth-service   signs with the PRIVATE key

2. Every other request
   user --token--> gateway           token valid? role allowed?
                      |
                      v
                   service           token valid? role allowed? own record?

3. Between services
   payroll-service --token of the same user--> employee-service   checks again
```

The gateway and the services fetch the **public** key from auth-service
(`/api/auth/jwks`). It can check tokens but not create them, so a break-in at
one of these services does not let anybody make tokens. Because every service
checks for itself, calling a service directly on its port does not help either.

## What is in a token

```json
{"iss":"ems-auth-service","sub":"5","roles":["EMPLOYEE"],"employee_id":7,"iat":...,"exp":...}
```

It is signed, so it cannot be changed. It is not encrypted, so it contains no
password, name or salary. It expires after 30 minutes.

## Roles

| | ADMIN | HR | FINANCE | EMPLOYEE |
|---|---|---|---|---|
| Read employees | all | all | all | own |
| Create, change, delete employees, onboarding | yes | yes | - | - |
| Read payroll | all | own | all | own |
| Create, change, delete payroll | yes | - | yes | - |
| Read attendance | all | all | own | own |
| Create, change, delete attendance | yes | yes | - | - |
| Send notifications | yes | yes | - | - |
| Users and roles, payroll actuator | yes | - | - | - |

Open without a token: registration, login, the public key (only directly at
auth-service) and the two health checks.

"Own" means: the employee an ADMIN has linked to the account.

## API

```
POST /api/auth/register           {"email":"asha@example.com","password":"at least 12 characters"}
POST /api/auth/login              same body, returns {"accessToken":"...","tokenType":"Bearer","expiresInSeconds":1800}
GET  /api/auth/me                 own account
GET  /api/auth/users              ADMIN
PUT  /api/auth/users/{id}/access  ADMIN  {"role":"EMPLOYEE","employeeId":7,"enabled":true}
```

After 5 failed logins an email is blocked for 15 minutes and gets
`429 Too Many Requests`, even with the right password. A successful login resets
the count.

Send the token with every other request:

```
curl -H "Authorization: Bearer <accessToken>" http://localhost:8080/api/employees/7
```

**A new account can log in but sees no records.** Emails are not verified, so
anybody could register with the email of a colleague. That is why an ADMIN has
to link the employee. The user then logs in again to get a token with the new
rights.

## Configuration

Set these environment variables, never write them into a file of the project:

| Variable | For | Meaning |
|---|---|---|
| `JWT_PRIVATE_KEY` | auth-service, required | Signs the tokens |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | auth-service, first start | Creates the first ADMIN |
| `JWT_EXPIRATION` | auth-service, optional | Default `30m` |
| `AUTH_JWKS_URI` | gateway and services, optional | Default `http://localhost:8085/api/auth/jwks` |
| `EUREKA_BIND_ADDRESS` | discovery-server, optional | Default `127.0.0.1`, only this computer |
| `DB_USERNAME`, `DB_PASSWORD` | all services with a database | As before |

Create a key once and keep it. With a new key all old tokens stop working:

```
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 |
  openssl pkcs8 -topk8 -nocrypt -outform DER | base64 -w0
```

(In Git Bash on Windows.) After the first start `ADMIN_PASSWORD` is no longer
needed and can be removed.

Start auth-service (port 8085) together with the others. Its database is created
on the first start.

## Where to find it

| What | Where |
|---|---|
| Registration, login, users | `auth-service`: `UserService` |
| Creating the token | `auth-service`: `TokenService` |
| Checking the token | `SecurityConfig` in the gateway and in every service |
| Rules per role | `@PreAuthorize` in the controllers, `SecurityConfig` in the gateway |
| Own records | `CurrentUser` in employee, payroll and attendance-service |
| Token to employee-service | `payroll-service`: `EmployeeClient` |

Kafka and RabbitMQ messages carry no token. The permission is checked when the
request arrives. Later steps, such as the onboarding Saga, run without a user.

## Known limitations

1. **A token cannot be taken back.** After a role change, or when an account is
   disabled, the old token works until it expires (30 minutes, plus one minute
   that is tolerated for different clocks). There is no logout and no refresh
   token.
2. **The login limit is simple.** It is kept in memory, so a restart clears it.
   It counts per email: somebody can block a colleague for 15 minutes on
   purpose, or try one common password with many emails.
3. **No email verification, password change or password reset.**
4. **No HTTPS.** Passwords and tokens are readable on the network. Use it only
   on one computer until HTTPS is added.
5. **Kafka has no login**, and RabbitMQ falls back to its default user `guest`.
   Whoever can reach the brokers can send messages, for example payroll
   commands. The Kafka container only listens on this computer.
6. **Eureka has no login.** It only listens on this computer by default.
7. **auth-service does not check that a linked employee exists**, and deleting an
   employee does not disable the account.
8. **HR and FINANCE users can also change their own employee or payroll record.**
9. **After a restart a service needs auth-service once** to fetch the public key.
   Until then it answers 500 and lets nobody in. Once it has the key, only
   registration, login and user management fail while auth-service is down.
