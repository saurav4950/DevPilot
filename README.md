# DevPilot

## GitHub sign-in (local development)

GitHub OAuth requires a GitHub OAuth App. Create one in GitHub Developer settings with this callback URL:

```text
http://localhost:8080/login/oauth2/code/github
```

Copy `backend/.env.example` to `backend/.env`, then set `GITHUB_CLIENT_ID` and `GITHUB_CLIENT_SECRET` to the values from that OAuth App. From the repository root, start the backend with:

```powershell
.\backend\run-local.ps1
```

The script selects the `github-auth` Spring profile, loads `backend/.env`, and stops with a clear message if either credential is missing. The backend redirects to the frontend at `http://localhost:3000` by default. Set `FRONTEND_URL` in `backend/.env` if the frontend uses a different address.
