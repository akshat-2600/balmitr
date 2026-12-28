"""Short read-only staging smoke test. Use a synthetic worker and a temporary token."""
import os

from locust import HttpUser, between, events, task
from locust.exception import StopUser


STAGING = "https://balmitr.duckdns.org"


@events.test_start.add_listener
def check_scope(environment, **kwargs):
    options = environment.parsed_options
    if (environment.host or STAGING) != STAGING or not 1 <= (options.num_users or 0) <= 3:
        raise SystemExit("Use 1 to 3 staging users.")
    if not os.environ.get("BALMITR_QA_TOKEN", "").strip():
        raise SystemExit("Missing short-lived synthetic AWW access token.")


class Worker(HttpUser):
    host = STAGING
    wait_time = between(3, 6)

    def on_start(self):
        if self.client.base_url != STAGING:
            raise StopUser()
        self.client.trust_env = False
        self.client.headers.update({
            "Authorization": "Bearer " + os.environ["BALMITR_QA_TOKEN"].strip(),
            "Accept": "application/json",
        })

    def read(self, path):
        with self.client.get(path, timeout=10, allow_redirects=False, catch_response=True) as response:
            if response.status_code != 200:
                response.failure(f"HTTP {response.status_code}")
            elif "application/json" not in response.headers.get("Content-Type", ""):
                response.failure("Expected JSON")
            else:
                try:
                    if not isinstance(response.json(), (list, dict)):
                        response.failure("Unexpected JSON shape")
                except ValueError:
                    response.failure("Invalid JSON")
        if response.status_code in (401, 403, 429):
            raise StopUser()

    @task
    def profile(self):
        self.read("/api/v1/users/me/")

    @task(2)
    def centres(self):
        self.read("/api/v1/centres/")

    @task
    def catalogue(self):
        self.read("/api/v1/foods/catalogue/")


@events.quitting.add_listener
def require_evidence(environment, **kwargs):
    stats = environment.stats
    routes = {entry.name for entry in stats.entries.values() if entry.num_requests}
    if stats.total.num_failures or len(routes) < 3:
        environment.process_exit_code = 1
