# Security: login, tokens and roles

Every request must say who is asking. A user logs in once at auth-service and
gets tokens (JWT). The access token is sent with every request, and every service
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

## Two tokens

| | Access token | Refresh token |
|---|---|---|
| Used for | Every request | Only to get a new access token |
| Valid for | 5 minutes | Until logout, at most 12 hours after the login |
| Checked by | Every service, without the database | auth-service, with the database |

The other services cannot see a logout. That is why the access token is short,
and why the refresh token exists: users do not have to log in every 5 minutes.

A refresh token works once and is replaced by a new one each time. If a used one
comes back, two people have it, so auth-service ends that session. The database
holds only a hash of it.

| What happens | Effect |
|---|---|
| Logout | Ends this session |
| Password change or reset | Ends all sessions of the user |
| Account disabled | Ends all sessions of the user |
| New role or linked employee | Counts from the next refresh on |

In all cases an access token that already exists works until it expires.

## What is in an access token

```json
{"iss":"ems-auth-service","sub":"5","roles":["EMPLOYEE"],"employee_id":7,"iat":...,"exp":...}
```

It is signed, so it cannot be changed. It is not encrypted, so it contains no
password, name or salary. It expires after 5 minutes.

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

Open without a token: registration, login, refresh, logout, using a reset code,
the public key (only directly at auth-service) and the two health checks.

"Own" means: the employee an ADMIN has linked to the account.

## API

```
POST /api/auth/register           {"email":"asha@example.com","password":"at least 12 characters"}
POST /api/auth/login              same body, returns {"accessToken":"...","tokenType":"Bearer","expiresInSeconds":300,"refreshToken":"..."}
POST /api/auth/refresh            {"refreshToken":"..."}, same answer as the login
POST /api/auth/logout             {"refreshToken":"..."}
POST /api/auth/password           with access token  {"currentPassword":"...","newPassword":"..."}
POST /api/auth/password-reset     {"resetCode":"...","newPassword":"..."}
GET  /api/auth/me                 own account
GET  /api/auth/users              ADMIN
PUT  /api/auth/users/{id}/access  ADMIN  {"role":"EMPLOYEE","employeeId":7,"enabled":true}
POST /api/auth/users/{id}/password-reset  ADMIN  returns {"resetCode":"...","expiresInSeconds":900}
```

After 5 failed logins an email is blocked for 15 minutes and gets
`429 Too Many Requests`, even with the right password. A successful login resets
the count.

Send the token with every other request:

```
curl --cacert "$USERPROFILE/.ems/tls-cert.pem" -H "Authorization: Bearer <accessToken>" https://localhost:8443/api/employees/7
```

**A new account can log in but sees no records.** Emails are not verified, so
anybody could register with the email of a colleague. That is why an ADMIN has
to link the employee. The user then refreshes the token or logs in again to get
the new rights.

**Forgotten password:** the project cannot send emails yet. An ADMIN creates a
reset code and hands it over after making sure who is asking. It works once,
for 15 minutes. An ADMIN cannot do this for their own account, so have two.

## Setup on your computer

```
powershell -ExecutionPolicy Bypass -File scripts\setup-local.ps1
powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1
powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1 -Stop
```

`setup-local.ps1` asks for the passwords and does not show them. It

1. copies the existing EMS databases to a backup file,
2. creates the MySQL user `ems_app`, which can only use the five EMS databases,
   with a new random password,
3. changes the password of `root`, if you want,
4. creates the key that signs the tokens,
5. creates a certificate for `https://localhost`,
6. asks for the first ADMIN.

Everything is stored in the folder `.ems` in your user folder, outside the
project. `secrets.xml` is encrypted by Windows, so only your user on this
computer can read it. The backup is **not** encrypted and contains salaries:
delete it when you no longer need it. Running the script again keeps the key, the
certificate and the ADMIN. The services need a restart afterwards, because
`ems_app` gets a new password.

`start-local.ps1` gives each service only the secrets it needs. MySQL, RabbitMQ
and Kafka must be running. Add `-Build` after changing code.

To start a service from the IDE instead, set the variables below in its run
configuration, but do not share that configuration.

### MySQL only for this computer

MySQL accepts connections from the network by default. To stop that, add these
lines under `[mysqld]` in `C:\ProgramData\MySQL\MySQL Server 8.0\my.ini` and
restart the service `MySQL80` as administrator:

```
bind-address=127.0.0.1
mysqlx-bind-address=127.0.0.1
```

## HTTPS

Clients reach only the gateway, and only with HTTPS (TLS 1.2 or 1.3) at
`https://localhost:8443`. All other services listen only on this computer, so
their unencrypted traffic does not leave it.

The local certificate is self-signed. Programs do not trust it until you tell
them: `--cacert` for curl, "CA certificates" in the settings of Postman.

For a deployment:

- Set `TLS_CERTIFICATE` and `TLS_PRIVATE_KEY` to the files of a real certificate,
  for example from Let's Encrypt.
- Set `GATEWAY_BIND_ADDRESS` to `0.0.0.0` and `GATEWAY_PORT` to `443`.
- If the services run on several computers, set `SERVICE_ADDRESS`,
  `EUREKA_BIND_ADDRESS`, `AUTH_JWKS_URI`, `DB_ADDRESS` and the Eureka address
  (`EUREKA_CLIENT_SERVICEURL_DEFAULTZONE`). Traffic between them is **not**
  encrypted by the project, so it needs an encrypted private network.
- Use the secret store of the platform instead of `secrets.xml`.

## Environment variables

| Variable | For | Meaning |
|---|---|---|
| `DB_USERNAME`, `DB_PASSWORD` | services with a database, required | MySQL login |
| `JWT_PRIVATE_KEY` | auth-service, required | Signs the tokens |
| `TLS_CERTIFICATE`, `TLS_PRIVATE_KEY` | gateway, required | PEM files, for example `file:C:/folder/cert.pem` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | auth-service, first start | Creates the first ADMIN |
| `JWT_EXPIRATION`, `SESSION_DURATION` | auth-service | Default `5m` and `12h` |
| `AUTH_JWKS_URI` | gateway and services | Default `http://localhost:8085/api/auth/jwks` |
| `DB_ADDRESS` | services with a database | Default `localhost:3306` |
| `SERVICE_ADDRESS`, `EUREKA_BIND_ADDRESS`, `GATEWAY_BIND_ADDRESS` | see above | Default `127.0.0.1` |
| `GATEWAY_PORT` | gateway | Default `8443` |

Without the script, a signing key can be created in Git Bash. With a new key all
old access tokens stop working:

```
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 |
  openssl pkcs8 -topk8 -nocrypt -outform DER | base64 -w0
```

## Where to find it

| What | Where |
|---|---|
| Registration, login, users | `auth-service`: `UserService` |
| Creating the access token | `auth-service`: `TokenService` |
| Refresh, logout | `auth-service`: `SessionService` |
| Password change and reset | `auth-service`: `PasswordService` |
| Checking the token | `SecurityConfig` in the gateway and in every service |
| Rules per role | `@PreAuthorize` in the controllers, `SecurityConfig` in the gateway |
| Own records | `CurrentUser` in employee, payroll and attendance-service |
| Token to employee-service | `payroll-service`: `EmployeeClient` |

Kafka and RabbitMQ messages carry no token. The permission is checked when the
request arrives. Later steps, such as the onboarding Saga, run without a user.

## Known limitations

1. **An access token cannot be taken back.** After a logout, a new password, a role
   change or when an account is disabled, it works until it expires (5 minutes,
   plus one minute that is tolerated for different clocks).
2. **The login limit is simple.** It is kept in memory, so a restart clears it.
   It counts per email: somebody can block a colleague for 15 minutes on
   purpose, or try one common password with many emails.
3. **No email verification, and a password reset needs an ADMIN.** If the only
   ADMIN forgets the password, there is no way back through the API.
4. **HTTPS ends at the gateway.** Behind it the services use HTTP, which is only
   safe on one computer or in an encrypted private network.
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
