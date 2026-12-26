"""Run with python -m tests.meal_demo. Only an ephemeral SQLite database is allowed."""
import json
import os
import secrets
import sys
from datetime import timedelta
from pathlib import Path
from tempfile import TemporaryDirectory
from wsgiref.simple_server import make_server


CHILD_ID = "00000000-0000-4000-8000-000000000007"
SOURCE = "Synthetic classroom exercise"


def require_classroom_database():
    from django.conf import settings
    from django.db import connection

    if settings.SETTINGS_MODULE != "config.settings.test":
        raise RuntimeError("Classroom requires config.settings.test before any settings overrides.")
    if connection.vendor != "sqlite" or connection.settings_dict["NAME"] != ":memory:":
        raise RuntimeError("Classroom requires SQLite with NAME=:memory:.")


def seed():
    from django.contrib.auth import get_user_model
    from django.utils import timezone
    from accounts.models import CentreAssignment
    from centres.models import Centre
    from children.models import Child, GrowthAssessment, Measurement
    from foods.models import FoodItem, Recipe, RecipeIngredient

    require_classroom_database()
    worker = get_user_model().objects.create_user(username="classroom-worker", role="aww")
    centre = Centre.objects.create(name="Classroom centre")
    CentreAssignment.objects.create(user=worker, centre=centre)
    today = timezone.localdate()
    child = Child.objects.create(pk=CHILD_ID, centre=centre, name="Synthetic record", sex="F",
                                 date_of_birth=today - timedelta(days=500), consent_status="recorded",
                                 consent_recorded_at=timezone.now())
    measurement = Measurement.objects.create(child=child, measured_by=worker, measurement_date=today,
                                             weight_kg=10, length_height_cm=80, position="lying", oedema=False)
    GrowthAssessment.objects.create(
        measurement=measurement, measurement_version=measurement.version, measurement_date=today,
        child_date_of_birth=child.date_of_birth, child_sex=child.sex, engine_version="fixture",
        reference_version="fixture", result={
            "ok": True, "warnings": [], "age_days": 500, "overall": "normal",
            "indicators": {key: {"status": "normal"} for key in ("waz", "haz", "whz")},
        })
    # Review gates are simulated exclusively on fictional records in this process.
    foods = {}
    for code, label, group, diet, allergens in (
        ("base", "Sample grain", "cereal_millet", "veg", []),
        ("pulse", "Sample pulse", "pulse_legume", "veg", []),
        ("dairy", "Sample dairy", "milk_dairy", "veg", ["milk"]),
        ("egg", "Sample egg", "egg", "egg", ["egg"]),
        ("fruit", "Sample fruit", "fruit", "veg", []),
    ):
        foods[code] = FoodItem.objects.create(
            food_id=code, name_en=label, group=group, diet=diet, min_age_months=0,
            seasons=["all"], price_band="low", reviewed=True, allergens=allergens)
    for code in ("pulse", "dairy", "egg"):
        recipe = Recipe.objects.create(name_en=f"Classroom bowl · {code}", min_age_months=0,
                                       steps="Match the two sample ingredient cards. No feeding instructions.",
                                       reviewed=True)
        for item in ("base", code):
            RecipeIngredient.objects.create(recipe=recipe, food=foods[item])
    return worker


def check_demo(app, meals, feedback):
    from django.core.cache import cache
    from django.test import RequestFactory
    from children.models import RecommendationFeedback

    factory = RequestFactory(HTTP_HOST="127.0.0.1:8017", HTTP_X_BALMITR_CLASSROOM="1")

    def request(path, data=None, expected=200):
        req = factory.get(path) if data is None else factory.post(path, data, content_type="application/json")
        statuses = []
        response = app(req.environ, lambda status, headers: statuses.append(int(status.split()[0])))
        try:
            body = b"".join(response)
        finally:
            response.close()
        if statuses != [expected]:
            raise RuntimeError(f"Classroom check expected HTTP {expected}, got {statuses}")
        return json.loads(body) if body and expected == 200 else None

    request("/api/v1/children/", expected=404)
    options = request(meals)
    payload = {"context": options["context"], "diet": "egg", "confirmed": True, "exclude_allergens": []}
    baseline = request(meals, payload)
    result = request(meals, dict(payload, exclude_allergens=["milk"]))
    if (len(baseline["recipes"]) != 3 or len(result["recipes"]) != 2
            or any(row["food_id"] == "dairy" for row in result["picks"])
            or any(i["food_id"] == "dairy" for r in result["recipes"] for i in r["ingredients"])):
        raise RuntimeError("Classroom exclusion check failed")
    request(feedback, {"receipt": result["receipt"], "helpful": True}, expected=204)
    rating = RecommendationFeedback.objects.get(receipt=result["receipt"])
    if not rating.helpful:
        raise RuntimeError("Classroom rating check failed")
    rating.delete()
    cache.clear()  # The isolated test settings use a private process-local cache.
    print("Classroom checks passed: scope, recipe filtering and feedback.", flush=True)


def main():
    os.environ["DJANGO_SETTINGS_MODULE"] = "config.settings.test"
    os.environ["DJANGO_SECRET_KEY"] = secrets.token_urlsafe(48)
    import django

    django.setup()
    from django.core.management import call_command
    from django.core.wsgi import get_wsgi_application
    from django.test import override_settings
    from django.urls import reverse
    from rest_framework_simplejwt.tokens import AccessToken

    # override_settings wraps the settings object and can mask SETTINGS_MODULE.
    # Check the original settings before any schema or fixture writes.
    require_classroom_database()
    call_command("migrate", interactive=False, verbosity=0)
    worker = seed()
    with TemporaryDirectory() as directory:
        path = Path(directory) / "classroom.json"
        path.write_text(json.dumps({
            "provisional": False, "version": "fixture-1", "source": SOURCE,
            "min_age_months_for_foods": 0, "max_measurement_age_days": 1,
            "meal_pattern": ["staple", "protein", "fruit"],
            "slots": {"staple": ["cereal_millet"], "protein": ["pulse_legume", "milk_dairy", "egg"],
                      "fruit": ["fruit"]},
            "tag_text": {}, "priority_tags": {}, "deprioritise_tags_for_overweight": [],
        }), encoding="utf-8")
        with override_settings(RECOMMENDATION_RULES_PATH=str(path), ALLOWED_HOSTS=["127.0.0.1"]):
            call_command("check_meal_setup")
            meals = reverse("child-recommendations", args=[CHILD_ID])
            feedback = reverse("child-recommendation-feedback", args=[CHILD_ID])
            allowed = {meals, feedback}
            application = get_wsgi_application()

            def classroom(environ, start_response):
                if (environ["PATH_INFO"] not in allowed or environ["REQUEST_METHOD"] not in ("GET", "POST")
                        or environ.get("HTTP_AUTHORIZATION") or environ.get("HTTP_X_BALMITR_CLASSROOM") != "1"):
                    start_response("404 Not Found", [("Content-Type", "text/plain")])
                    from django.http import HttpResponse
                    return HttpResponse(b"Classroom routes only", status=404)
                environ["HTTP_AUTHORIZATION"] = f"Bearer {AccessToken.for_user(worker)}"
                return application(environ, start_response)

            check_demo(classroom, meals, feedback)
            if "--check" in sys.argv:
                return
            # Single thread keeps every request on the same in-memory SQLite connection.
            with make_server("0.0.0.0", 8017, classroom) as server:
                print("Synthetic classroom service ready on port 8017", flush=True)
                server.serve_forever()


if __name__ == "__main__":
    main()
