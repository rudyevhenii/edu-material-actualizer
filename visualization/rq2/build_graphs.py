#!/usr/bin/env python3
"""Build thesis-oriented charts for System One classifier evaluation.

Expected dataset layout (run from the project root):
    src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets/
        en/result/{d1,kev,tev1}/*.csv
        ua/result/{d1,kev,tev1}/*.csv

Each result CSV must contain at least:
    expected_label, predicted_label

The script reads each model's available CSV files independently. A model
without any eligible CSV files is skipped without interrupting the remaining
models or languages. Metrics can therefore cover different file subsets;
the sample count is included in the chart legend and summary CSV.

Use --exclude-files to exclude one or more gold datasets used for threshold
selection in RQ1.
"""

from __future__ import annotations

import argparse
import matplotlib.pyplot as plt
import numpy as np
import pandas as pd
import re
import sys
from pathlib import Path
from typing import Iterable, Sequence

MODELS = ("d1", "kev", "tev1")
LANGUAGES = ("en", "ua")
METRICS = ("Accuracy", "Precision", "Recall", "F1-score")

METRIC_LABELS = {
    "Accuracy": "Accuracy",
    "Precision": "Precision",
    "Recall": "Recall",
    "F1-score": "F1-score",
}

MODEL_COLORS = {
    "d1": "#315B7D",
    "kev": "#4F817C",
    "tev1": "#9AADC0",
}

LANGUAGE_LABELS = {
    "en": "англійська мова",
    "ua": "українська мова",
}

# Default RQ1 gold dataset. Override it with --exclude-files when another
# dataset was used for threshold selection.
DEFAULT_EXCLUDED_FILES = ("AI-Driven Entrepreneurial Management.csv",)

TRUE_VALUES = {"true", "1", "1.0", "yes", "y"}
FALSE_VALUES = {"false", "0", "0.0", "no", "n"}


def normalize_file_key(value: str) -> str:
    """Normalize a CSV filename or stem for case-insensitive matching."""
    name = Path(value.strip()).name
    return Path(name).stem.casefold()


def parse_bool(
    value: object,
    *,
    csv_path: Path,
    column: str,
    row_number: int,
) -> bool:
    """Parse a CSV boolean value and fail clearly on unexpected labels."""
    normalized = str(value).strip().lower()

    if normalized in TRUE_VALUES:
        return True
    if normalized in FALSE_VALUES:
        return False

    raise ValueError(
        f"Невідоме значення {value!r} у стовпці '{column}', "
        f"рядок {row_number}, файл: {csv_path}"
    )


def natural_sort_key(value: str) -> list[object]:
    """Sort file names naturally, so file_2 appears before file_10."""
    return [
        int(part) if part.isdigit() else part.lower()
        for part in re.split(r"(\d+)", value)
    ]


def discover_model_files(
    dataset_root: Path,
    language: str,
    models: Iterable[str],
    excluded_files: set[str],
) -> dict[str, list[Path]]:
    """Find available CSV files independently for each model.

    A model with no CSV files after exclusions is skipped. Other models and
    languages continue to be processed; files do not have to exist for every
    model in order to produce the available results.
    """
    files_by_model: dict[str, list[Path]] = {}

    for model in models:
        model_dir = dataset_root / language / "result" / model

        if not model_dir.is_dir():
            print(
                f"Попередження: директорію моделі не знайдено, модель буде "
                f"пропущено ({language}/{model}): {model_dir}",
                file=sys.stderr,
            )
            continue

        csv_files = sorted(
            (
                path
                for path in model_dir.glob("*.csv")
                if normalize_file_key(path.name) not in excluded_files
            ),
            key=lambda path: natural_sort_key(path.stem),
        )

        if not csv_files:
            print(
                f"Попередження: для мови '{language}' і моделі '{model}' "
                "не знайдено CSV-файлів після виключення еталонного набору. "
                "Модель пропущено.",
                file=sys.stderr,
            )
            continue

        files_by_model[model] = csv_files
        print(
            f"{LANGUAGE_LABELS[language]}, {model}: "
            f"знайдено CSV-файлів — {len(csv_files)}"
        )

    return files_by_model


def read_model_results(
    csv_files: Sequence[Path],
    language: str,
    model: str,
) -> pd.DataFrame:
    """Read and combine an already selected list of result CSV files."""
    if not csv_files:
        raise ValueError(
            f"Для мови '{language}' і моделі '{model}' не передано CSV-файлів."
        )

    frames: list[pd.DataFrame] = []

    for csv_path in csv_files:
        frame = pd.read_csv(csv_path, dtype=str, keep_default_na=False)
        frame.columns = [str(column).strip().lower() for column in frame.columns]

        required_columns = {"expected_label", "predicted_label"}
        missing = required_columns.difference(frame.columns)
        if missing:
            raise ValueError(
                f"У файлі {csv_path} відсутні обов'язкові стовпці: "
                f"{', '.join(sorted(missing))}"
            )

        # Ignore fully empty rows, but reject rows where only one label is absent.
        expected_raw = frame["expected_label"].astype(str).str.strip()
        predicted_raw = frame["predicted_label"].astype(str).str.strip()

        fully_empty = expected_raw.eq("") & predicted_raw.eq("")
        partially_empty = expected_raw.eq("") ^ predicted_raw.eq("")

        if partially_empty.any():
            bad_row = int(np.flatnonzero(partially_empty.to_numpy())[0]) + 2
            raise ValueError(
                f"Порожня мітка в одному зі стовпців, рядок {bad_row}: {csv_path}"
            )

        frame = frame.loc[~fully_empty].copy()
        if frame.empty:
            print(
                f"Попередження: файл не містить рядків із мітками й буде пропущений: {csv_path}",
                file=sys.stderr,
            )
            continue

        frame["expected_label"] = [
            parse_bool(
                value,
                csv_path=csv_path,
                column="expected_label",
                row_number=index + 2,
            )
            for index, value in enumerate(frame["expected_label"].tolist())
        ]
        frame["predicted_label"] = [
            parse_bool(
                value,
                csv_path=csv_path,
                column="predicted_label",
                row_number=index + 2,
            )
            for index, value in enumerate(frame["predicted_label"].tolist())
        ]

        frame["source_file"] = csv_path.stem
        frame["model"] = model
        frame["language"] = language

        frames.append(
            frame[
                [
                    "expected_label",
                    "predicted_label",
                    "source_file",
                    "model",
                    "language",
                ]
            ]
        )

    if not frames:
        raise ValueError(
            f"Для мови '{language}' і моделі '{model}' вибрані файли "
            "не містять жодного рядка з мітками."
        )

    return pd.concat(frames, ignore_index=True)


def calculate_metrics(frame: pd.DataFrame) -> dict[str, float | int]:
    """Calculate binary classification metrics; True means actualization is needed."""
    expected = frame["expected_label"].astype(bool).to_numpy()
    predicted = frame["predicted_label"].astype(bool).to_numpy()

    tp = int(np.sum(expected & predicted))
    tn = int(np.sum(~expected & ~predicted))
    fp = int(np.sum(~expected & predicted))
    fn = int(np.sum(expected & ~predicted))
    total = len(frame)

    accuracy = (tp + tn) / total if total else 0.0
    precision = tp / (tp + fp) if (tp + fp) else 0.0
    recall = tp / (tp + fn) if (tp + fn) else 0.0
    f1 = (
        2 * precision * recall / (precision + recall)
        if (precision + recall)
        else 0.0
    )

    return {
        "samples": total,
        "Accuracy": accuracy,
        "Precision": precision,
        "Recall": recall,
        "F1-score": f1,
        "TP": tp,
        "TN": tn,
        "FP": fp,
        "FN": fn,
    }


def configure_plot_style() -> None:
    """Set a restrained style suitable for figures in an academic document."""
    plt.rcParams.update(
        {
            "font.family": "sans-serif",
            "font.sans-serif": ["Arial", "DejaVu Sans"],
            "font.size": 10,
            "axes.titlesize": 13,
            "axes.titleweight": "semibold",
            "axes.labelsize": 10,
            "xtick.labelsize": 9,
            "ytick.labelsize": 9,
            "legend.fontsize": 9,
            "figure.facecolor": "white",
            "axes.facecolor": "white",
            "savefig.facecolor": "white",
            "axes.edgecolor": "#B8C2CC",
            "axes.labelcolor": "#263442",
            "xtick.color": "#344454",
            "ytick.color": "#344454",
            "text.color": "#263442",
        }
    )


def style_axes(ax: plt.Axes) -> None:
    ax.set_axisbelow(True)
    ax.grid(axis="y", color="#E7ECF0", linewidth=0.8)
    ax.spines["top"].set_visible(False)
    ax.spines["right"].set_visible(False)
    ax.spines["left"].set_color("#B8C2CC")
    ax.spines["bottom"].set_color("#B8C2CC")


def create_comparison_chart(
    language: str,
    metrics_by_model: dict[str, dict[str, float | int]],
    output_path: Path,
) -> None:
    """Create one grouped bar chart comparing all selected classifiers."""
    models = [model for model in MODELS if model in metrics_by_model]
    x = np.arange(len(METRICS))
    bar_width = 0.22 if len(models) == 3 else 0.62 / max(1, len(models))

    fig, ax = plt.subplots(figsize=(9.2, 5.4), constrained_layout=True)
    offsets = (np.arange(len(models)) - (len(models) - 1) / 2) * bar_width

    for offset, model in zip(offsets, models):
        values = [float(metrics_by_model[model][metric]) for metric in METRICS]
        bars = ax.bar(
            x + offset,
            values,
            width=bar_width * 0.92,
            color=MODEL_COLORS[model],
            label=f"{model} (n={metrics_by_model[model]['samples']})",
            edgecolor="white",
            linewidth=0.7,
            zorder=3,
        )
        ax.bar_label(
            bars,
            labels=[f"{value:.1%}" for value in values],
            padding=3,
            fontsize=8,
            color="#263442",
        )

    ax.set_title(
        f"Порівняння якості класифікаторів — {LANGUAGE_LABELS[language]}",
        pad=14,
    )
    ax.set_ylabel("Значення метрики, %")
    ax.set_xlabel("Оціночна метрика", labelpad=8)
    ax.set_xticks(x, [METRIC_LABELS[metric] for metric in METRICS])
    ax.set_ylim(0, 1.17)

    y_ticks = np.arange(0, 1.01, 0.2)
    ax.set_yticks(y_ticks, [f"{value:.0%}" for value in y_ticks])
    ax.legend(
        frameon=False,
        ncols=len(models),
        loc="upper center",
        bbox_to_anchor=(0.5, -0.16),
    )
    style_axes(ax)

    fig.savefig(output_path, dpi=300, bbox_inches="tight")
    plt.close(fig)


def create_file_f1_heatmap(
    language: str,
    data_by_model: dict[str, pd.DataFrame],
    output_path: Path,
) -> None:
    """Create a per-file F1-score heatmap for files available per model."""
    file_names = sorted(
        {
            name
            for frame in data_by_model.values()
            for name in frame["source_file"].unique()
        },
        key=natural_sort_key,
    )
    models = [model for model in MODELS if model in data_by_model]

    matrix = np.full((len(file_names), len(models)), np.nan, dtype=float)
    for column, model in enumerate(models):
        frame = data_by_model[model]
        for row, file_name in enumerate(file_names):
            file_frame = frame.loc[frame["source_file"] == file_name]
            if not file_frame.empty:
                matrix[row, column] = float(calculate_metrics(file_frame)["F1-score"])

    figure_height = max(4.8, min(13.0, 2.4 + len(file_names) * 0.34))
    fig, ax = plt.subplots(figsize=(8.4, figure_height), constrained_layout=True)
    masked_matrix = np.ma.masked_invalid(matrix)
    image = ax.imshow(masked_matrix, cmap="Blues", vmin=0, vmax=1, aspect="auto")

    ax.set_title(f"F1-score за окремими файлами — {LANGUAGE_LABELS[language]}", pad=14)
    ax.set_xlabel("Класифікатор", labelpad=8)
    ax.set_ylabel("Файл набору даних", labelpad=8)
    ax.set_xticks(np.arange(len(models)), models)
    ax.set_yticks(np.arange(len(file_names)), file_names)
    ax.tick_params(axis="y", labelsize=8)

    for row in range(len(file_names)):
        for column in range(len(models)):
            value = matrix[row, column]
            if np.isfinite(value):
                text_color = "white" if value >= 0.62 else "#263442"
                ax.text(
                    column,
                    row,
                    f"{value:.1%}",
                    ha="center",
                    va="center",
                    fontsize=8,
                    color=text_color,
                )
            else:
                ax.text(
                    column,
                    row,
                    "—",
                    ha="center",
                    va="center",
                    fontsize=9,
                    color="#7A8793",
                )

    colorbar = fig.colorbar(image, ax=ax, fraction=0.035, pad=0.035)
    colorbar.set_label("F1-score", rotation=90, labelpad=10)
    colorbar_ticks = np.linspace(0, 1, 6)
    colorbar.set_ticks(
        colorbar_ticks,
        labels=[f"{value:.0%}" for value in colorbar_ticks],
    )

    ax.set_xticks(np.arange(-0.5, len(models), 1), minor=True)
    ax.set_yticks(np.arange(-0.5, len(file_names), 1), minor=True)
    ax.grid(which="minor", color="white", linewidth=1.2)
    ax.tick_params(which="minor", bottom=False, left=False)
    for spine in ax.spines.values():
        spine.set_visible(False)

    fig.savefig(output_path, dpi=300, bbox_inches="tight")
    plt.close(fig)


def write_summary_csv(
    all_metrics: Iterable[dict[str, object]],
    output_path: Path,
) -> None:
    summary = pd.DataFrame(list(all_metrics))
    ordered_columns = [
        "language",
        "model",
        "samples",
        "Accuracy",
        "Precision",
        "Recall",
        "F1-score",
        "TP",
        "TN",
        "FP",
        "FN",
    ]
    summary = summary[ordered_columns]

    for metric in METRICS:
        summary[metric] = summary[metric].map(lambda value: round(float(value), 6))

    summary.to_csv(output_path, index=False, encoding="utf-8-sig")


def write_language_average_csv(
    all_metrics: Iterable[dict[str, object]],
    output_path: Path,
) -> None:
    """Write unweighted means over the languages actually evaluated."""
    summary = pd.DataFrame(list(all_metrics))
    rows: list[dict[str, object]] = []

    for model in MODELS:
        model_rows = summary.loc[summary["model"] == model]
        if model_rows.empty:
            continue

        row: dict[str, object] = {
            "model": model,
            "languages": ",".join(model_rows["language"].tolist()),
        }
        for metric in METRICS:
            # This is the arithmetic mean of available language-level metrics,
            # not a pooled score over all individual samples.
            row[f"{metric}_mean_available_languages"] = float(model_rows[metric].mean())
        rows.append(row)

    average_columns = [f"{metric}_mean_available_languages" for metric in METRICS]
    result = pd.DataFrame(
        rows,
        columns=["model", "languages", *average_columns],
    )

    for column in average_columns:
        if column in result.columns:
            result[column] = result[column].map(lambda value: round(float(value), 6))

    result.to_csv(output_path, index=False, encoding="utf-8-sig")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Створення порівняльних графіків якості класифікаторів System One."
    )
    parser.add_argument(
        "--project-root",
        type=Path,
        default=Path.cwd(),
        help="Коренева директорія Java-проєкту (за замовчуванням — поточна директорія).",
    )
    parser.add_argument(
        "--dataset-root",
        type=Path,
        default=None,
        help="Необов'язковий шлях до директорії datasets.",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=None,
        help="Необов'язкова директорія для PNG і CSV результатів.",
    )
    parser.add_argument(
        "--exclude-files",
        nargs="*",
        default=list(DEFAULT_EXCLUDED_FILES),
        metavar="FILE",
        help=(
            "Назви CSV-файлів, які потрібно виключити (наприклад, еталонний набір RQ1). "
            "За замовчуванням виключається AI-Driven Entrepreneurial Management.csv. "
            "Передай --exclude-files без значень, щоб нічого не виключати."
        ),
    )
    parser.add_argument(
        "--models",
        nargs="+",
        choices=MODELS,
        default=list(MODELS),
        help="Моделі для порівняння. За замовчуванням: d1 kev tev1.",
    )
    parser.add_argument(
        "--languages",
        nargs="+",
        choices=LANGUAGES,
        default=list(LANGUAGES),
        help="Мови для аналізу. За замовчуванням: en ua.",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    project_root = args.project_root.resolve()

    dataset_root = (
        args.dataset_root.resolve()
        if args.dataset_root
        else project_root
        / "src"
        / "test"
        / "resources"
        / "dev"
        / "rudyevhenii"
        / "edu_material_actualizer"
        / "systemone"
        / "datasets"
    )
    output_dir = (
        args.output_dir.resolve()
        if args.output_dir
        else project_root / "visualization" / "rq2" / "output"
    )
    output_dir.mkdir(parents=True, exist_ok=True)

    if not dataset_root.exists():
        print(
            f"Помилка: не знайдено директорію наборів даних: {dataset_root}",
            file=sys.stderr,
        )
        print(
            "Запусти скрипт із кореня проєкту або передай --dataset-root.",
            file=sys.stderr,
        )
        return 2

    excluded_files = {
        normalize_file_key(name)
        for name in args.exclude_files
    }
    configure_plot_style()
    all_summary_rows: list[dict[str, object]] = []
    processed_languages: list[str] = []

    try:
        for language in args.languages:
            files_by_model = discover_model_files(
                dataset_root=dataset_root,
                language=language,
                models=args.models,
                excluded_files=excluded_files,
            )

            if not files_by_model:
                print(
                    f"Попередження: для мови '{language}' немає моделей "
                    "із доступними CSV-файлами. Мову пропущено.",
                    file=sys.stderr,
                )
                continue

            data_by_model: dict[str, pd.DataFrame] = {}
            metrics_by_model: dict[str, dict[str, float | int]] = {}

            for model, csv_files in files_by_model.items():
                try:
                    frame = read_model_results(csv_files, language, model)
                except ValueError as error:
                    # A model whose available CSV files contain no usable rows
                    # is skipped without stopping other models/languages.
                    if "не містять жодного рядка з мітками" in str(error):
                        print(
                            f"Попередження: {error} Модель буде пропущено.",
                            file=sys.stderr,
                        )
                        continue
                    raise

                data_by_model[model] = frame
                metrics = calculate_metrics(frame)
                metrics_by_model[model] = metrics
                all_summary_rows.append(
                    {
                        "language": language,
                        "model": model,
                        **metrics,
                    }
                )

            if not metrics_by_model:
                print(
                    f"Попередження: для мови '{language}' не залишилося "
                    "моделей із придатними даними. Мову пропущено.",
                    file=sys.stderr,
                )
                continue

            create_comparison_chart(
                language,
                metrics_by_model,
                output_dir / f"system_one_metrics_{language}.png",
            )
            create_file_f1_heatmap(
                language,
                data_by_model,
                output_dir / f"system_one_file_f1_{language}.png",
            )
            processed_languages.append(language)

    except (FileNotFoundError, ValueError, pd.errors.ParserError) as error:
        print(
            f"Помилка під час обробки наборів даних: {error}",
            file=sys.stderr,
        )
        return 1

    if not all_summary_rows:
        print(
            "Помилка: не знайдено жодного придатного CSV-файлу для "
            "вибраних моделей і мов. Перевір директорії та параметр "
            "--exclude-files.",
            file=sys.stderr,
        )
        return 1

    write_summary_csv(
        all_summary_rows,
        output_dir / "system_one_metrics_summary.csv",
    )
    write_language_average_csv(
        all_summary_rows,
        output_dir / "system_one_metrics_language_average.csv",
    )

    print("\nГрафіки та зведені таблиці збережено в:")
    print(output_dir)
    print(f"Оброблені мови: {', '.join(processed_languages)}")
    print(
        "Виключені файли: "
        + (", ".join(sorted(excluded_files)) if excluded_files else "немає")
    )
    print(
        "Файли оброблялися незалежно для кожної моделі; моделі без "
        "доступних CSV-файлів пропускалися."
    )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
