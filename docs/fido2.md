# FIDO2 login (passkeys)

The FIDO2 server is part of plp-admin.

| What | Where |
|---|---|
| Registration codes and keys | `/admin/fido`, also at the user on the page **Users** |
| Pages for the users | `/webauthn/register.html`, `/webauthn/login.html`, `/webauthn/dashboard.html` |
| Endpoints | `POST /webauthn/register/start`, `/register/finish`, `/login/options`, `/login/verify`, `/logout`, `GET /webauthn/session`, `/webauthn/domain` |

- **Register a key:** create the user with an email, **New code**, give the code to the user. It registers exactly one
  key on `register.html`. **Delete code** withdraws an unused code. A user can have any number of keys.
- Your own pages can use the same endpoints; `register.html` and `login.html` in
  `src/main/resources/public/webauthn` show how.
- A key belongs to one domain; `register.html` shows which. Normally it is the domain of that page. `webauthn.rpid` sets
  a domain above it for registration and login, for example `company.com`: a key registered on `admin.company.com` then
  also works on `login.company.com`. Set it before the first key is registered: keys of another domain no longer work.
  Do not use a domain that you share with others.
- **nginx** (without the installer): `/webauthn/` is public, but must point to `/webauthn/` of plp-admin and never to
  `/`, otherwise `/admin/` would be reachable below it, past the settings for `/admin/`.

```nginx
location /webauthn/ {
    proxy_pass          http://localhost:7070/webauthn/;
    proxy_set_header    Host              $host;
    proxy_set_header    X-Real-IP         $remote_addr;
    proxy_set_header    X-Forwarded-For   $proxy_add_x_forwarded_for;
    proxy_set_header    X-Forwarded-Proto $scheme;
}
```

- `webauthn.enabled=false` switches the endpoints and pages off, `webauthn.signcount.check` controls the check of the
  sign counter.
