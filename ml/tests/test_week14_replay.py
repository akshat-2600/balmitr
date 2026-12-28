import json
import sys
from unittest.mock import patch

import pytest

from experiments.nfhs import reproduce


def test_versions_only_pin_installed_support_packages():
    def lookup(name):
        if name in {"six", "tzdata"}:
            raise reproduce.PackageNotFoundError(name)
        return "1.2.3"

    with patch.object(reproduce, "version", side_effect=lookup):
        versions = reproduce.training_versions()
    assert "six" not in versions
    assert "tzdata" not in versions
    assert versions["python-dateutil"] == "1.2.3"
    assert versions["scikit-learn"] == "1.2.3"


def test_missing_core_dependency_still_fails():
    with patch.object(reproduce, "version", side_effect=reproduce.PackageNotFoundError("numpy")):
        with pytest.raises(reproduce.PackageNotFoundError):
            reproduce.training_versions()


def test_replay_rejects_changed_survey_before_training(tmp_path, monkeypatch):
    pytest.importorskip("sklearn")
    survey = tmp_path / "synthetic.dta"
    survey.write_bytes(b"synthetic")
    first = tmp_path / "first"
    argv = ["reproduce", "--kr", str(survey), "--out", str(first)]
    monkeypatch.setattr(sys, "argv", argv)
    with patch("experiments.nfhs.train_screening_model.main") as fit:
        reproduce.main()
        manifest = first / "manifest.json"
        assert json.loads(manifest.read_text())["folds"] == 5
        assert "scikit-learn==" in (first / "training.txt").read_text()
        survey.write_bytes(b"changed")
        argv[-1] = str(tmp_path / "second")
        argv.extend(["--replay", str(manifest)])
        with pytest.raises(SystemExit):
            reproduce.main()
        fit.assert_called_once()
