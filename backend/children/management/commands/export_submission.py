"""Export application metadata only. No model instances or credentials."""
import json
import re
from pathlib import Path

from django.apps import apps
from django.conf import settings
from django.core.serializers.json import DjangoJSONEncoder
from django.core.management.base import BaseCommand, CommandError
from drf_spectacular.generators import SchemaGenerator
from drf_spectacular.validation import validate_schema


CORE = ("accounts", "centres", "children", "foods")
METHODS = {"get", "post", "put", "patch", "delete"}


def verify_routes(schema):
    inventory = (Path(settings.BASE_DIR) / "config/v1_routes.txt").read_text(encoding="utf8")
    expected = {(path, method) for path, *methods in
                (line.split() for line in inventory.splitlines() if line.strip()) for method in methods}
    actual = set()
    for url, operations in schema["paths"].items():
        if url.startswith("/api/v1/") and url != "/api/v1/":
            path = re.sub(r"\{[^}]+\}", "{id}", url.removeprefix("/api/v1/"))
            actual.update((path, verb.upper()) for verb in operations if verb in METHODS)
    if actual != expected:
        raise CommandError(f"API mismatch. Missing {sorted(expected - actual)}, extra {sorted(actual - expected)}")
    return len(actual)


def model_docs():
    dictionary = ["# BalMitr application data dictionary", "",
                  "Django field types and declared constraints. NULL refers to database storage.",
                  "Framework tables and credentials are excluded. No record values are exported."]
    diagram = ["erDiagram"]
    for app in CORE:
        for model in sorted(apps.get_app_config(app).get_models(), key=lambda m: m.__name__):
            meta = model._meta
            name = model.__name__
            diagram.append(f"    {name} {{")
            links = []
            dictionary.extend(["", f"## {name} (`{meta.db_table}`)", "",
                               "| Column | Type | NULL | Constraints and references |",
                               "|---|---|---|---|"])
            for field in meta.concrete_fields:
                kind = field.get_internal_type()
                spec = kind
                if kind == "DecimalField":
                    spec += f"({field.max_digits},{field.decimal_places})"
                elif field.max_length:
                    spec += f"({field.max_length})"
                notes = []
                if field.primary_key:
                    notes.append("PK")
                elif field.unique:
                    notes.append("unique")
                elif field.db_index:
                    notes.append("indexed")
                if field.is_relation:
                    parent = field.related_model.__name__
                    notes.append(f"{parent}.{field.target_field.column} on delete {field.remote_field.on_delete.__name__}")
                    left = "|o" if field.null else "||"
                    right = "o|" if field.unique else "o{"
                    links.append(f"    {parent} {left}--{right} {name} : {field.name}")
                if field.choices:
                    notes.append("choices " + ", ".join(str(k) for k, _ in field.flatchoices))
                key = " PK" if field.primary_key else " FK" if field.is_relation else ""
                diagram.append(f"        {kind} {field.column}{key}")
                dictionary.append(f"| `{field.column}` | {spec} | {'yes' if field.null else 'no'} | "
                                  + ", ".join(notes).replace("|", "&#124;") + " |")
            diagram.extend(["    }", *links])
            for item in (*meta.constraints, *meta.indexes):
                dictionary.extend(["", f"- `{item!r}`"])
            for field in meta.local_many_to_many:
                dictionary.extend(["", f"- {field.name} via `{field.remote_field.through._meta.db_table}`"])
    return {"erd.mmd": "\n".join(diagram) + "\n", "dictionary.md": "\n".join(dictionary) + "\n"}


class Command(BaseCommand):
    help = "Validate OpenAPI against the frozen API and export the schema, ERD and data dictionary."

    def add_arguments(self, parser):
        parser.add_argument("--output", required=True, type=Path)

    def handle(self, *args, **options):
        output = options["output"]
        if output.exists() and (not output.is_dir() or any(output.iterdir())):
            raise CommandError("Choose an empty export directory.")
        schema = SchemaGenerator().get_schema(request=None, public=True)
        validate_schema(schema)
        count = verify_routes(schema)
        files = model_docs()
        files["openapi.json"] = json.dumps(
            schema, cls=DjangoJSONEncoder, ensure_ascii=False, indent=2, allow_nan=False
        ) + "\n"
        output.mkdir(parents=True, exist_ok=True)
        for name, content in files.items():
            with (output / name).open("x", encoding="utf8") as stream:
                stream.write(content)
        self.stdout.write(f"Verified {count} API operations and exported {len(files)} files.")
