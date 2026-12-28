FROM balmitr-week15-check:latest
RUN python -m pip install --no-cache-dir -r requirements-dev.txt && python -m pip check
ENV DJANGO_SETTINGS_MODULE=config.settings.test
