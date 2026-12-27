from django.core.management.base import BaseCommand, CommandError
from django.db import transaction
from foods.models import FoodItem, Guidance, Recipe, RecipeIngredient


class Command(BaseCommand):
    help = "Create missing bilingual drafts only. Existing records and reviews are preserved."

    @transaction.atomic
    def handle(self, *args, **options):
        try:
            from balmitr_ml.guidance import DRAFTS, NIN
        except ImportError as exc:
            raise CommandError("Use the growth image with the ML package.") from exc
        for topic, start, end, source, en, hi in DRAFTS:
            for lang, (title, body) in (("en", en), ("hi", hi)):
                Guidance.objects.get_or_create(topic=topic, min_months=start, language=lang,
                    defaults=dict(max_months=end, source=source, title=title, body=body))
        for key, names, ids in [
            ("rice-moong", ("Rice and moong khichdi", "चावल और मूंग की खिचड़ी"), ["rice", "moong_dal"]),
            ("rice-masoor", ("Rice and masoor khichdi", "चावल और मसूर की खिचड़ी"), ["rice", "masoor_dal"]),
        ]:
            foods = list(FoodItem.objects.filter(food_id__in=ids))
            if len(foods) != len(ids):
                self.stdout.write("Missing starter ingredients for " + key)
                continue
            if Recipe.objects.filter(name_en=names[0]).exists():
                continue
            recipe, created = Recipe.objects.get_or_create(draft_key=key, defaults=dict(
                name_en=names[0], name_hi=names[1], min_age_months=6, max_age_months=23, source=NIN,
                steps="Wash and cook the rice and lentils thoroughly in water until soft. Mash.",
                steps_hi="चावल और दाल धोकर पानी में अच्छी तरह नरम होने तक पकाएँ और मसलें।"))
            if created:
                for food in foods:
                    RecipeIngredient.objects.create(recipe=recipe, food=food)
        self.stdout.write("Draft seed complete. No approvals granted.")
