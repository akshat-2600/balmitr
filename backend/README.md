# Backend: Week 3 skeleton

Django/DRF project skeleton with `/api/docs/` and `/api/schema/`. There are no child, centre, authentication, or growth APIs yet. Student 4 owns the planned domain models and database migrations; the default Django user is a temporary development scaffold and must be replaced with the Week 4 custom user before creating persistent production data.

## Docker development

Install Docker and Compose. In PowerShell, set `DJANGO_SECRET_KEY`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, and `MYSQL_ROOT_PASSWORD` in the session, using distinct nonempty development values. Do not commit credentials. Then from this directory:

```powershell
docker compose up --build -d
docker compose exec web python manage.py migrate
docker compose exec web python manage.py seed_dev
```

Open `http://127.0.0.1:8000/api/docs/`. The seed command is an intentionally empty, idempotent placeholder until approved synthetic fixtures and models exist. `docker compose down` stops containers; the database volume persists. This Compose configuration and Django's development server are for local development only.

## Local checks

Python 3.11 and MySQL client development libraries are needed. Install `requirements-dev.txt` in a virtual environment. To run checks without a MySQL service, use the isolated in-memory test settings:

```powershell
ruff check .
python manage.py check --settings=config.settings.test
python manage.py test --settings=config.settings.test
```

Development and production settings require `DJANGO_SECRET_KEY`, `MYSQL_DATABASE`, `MYSQL_USER`, and `MYSQL_PASSWORD`; `MYSQL_HOST` defaults to `db` and `MYSQL_PORT` to `3306`. Production also requires `DJANGO_ALLOWED_HOSTS` (comma-separated). `config.settings.prod` disables debug and enables secure cookies and HTTPS redirect; deployment hardening and HTTPS proxy configuration remain Week 14 work.

The checked-in Week 2 OpenAPI document is a planning contract. The generated schema reflects only implemented endpoints and must not be confused with the draft authentication API.
