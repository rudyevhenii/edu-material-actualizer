#!/usr/bin/env python3
"""Побудова графіка та CSV-звітів для підбору порогів класифікаторів System One.

Очікувана структура вхідних даних:
    data/
        AI-Driven Entrepreneurial Management.csv
        scores/
            d1.csv
            kev.csv
            tev1.csv

Еталонний CSV повинен містити стовпці id та expected_label.
Файли оцінок моделей повинні містити стовпці id та result.

Оцінки result трактуються як початкові числові оцінки моделі в діапазоні [0, 1].
Для кожного порога прогноз обчислюється за правилом result >= threshold.
Записи зіставляються за id, а не за порядком рядків.
"""

from __future__ import annotations

import argparse
import csv
import math
import matplotlib.pyplot as plt
import numpy as np
import sys
from matplotlib.ticker import PercentFormatter
from pathlib import Path
from typing import Any

MODEL_ORDER = ("d1", "kev", "tev1")
MODEL_COLORS = {
    "d1": "#315B7D",
    "kev": "#4F817C",
    "tev1": "#9AADC0",
}


TRUE_VALUES = {"true", "1", "1.0", "yes", "y"}
FALSE_VALUES = {"false", "0", "0.0", "no", "n"}


# -----------------------------------------------------------------------------
# Читання та перевірка вхідних файлів
# -----------------------------------------------------------------------------

def read_csv_rows(path: Path) -> list[dict[str, str]]:
    """Зчитати CSV, нормалізувавши назви стовпців."""
    with path.open("r", encoding="utf-8-sig", newline="") as file:
        reader = csv.DictReader(file)
        if not reader.fieldnames:
            raise ValueError(f"У CSV-файлі відсутній заголовок: {path}")

        rows: list[dict[str, str]] = []
        for raw_row in reader:
            row = {
                str(key).strip().lower(): (value or "").strip()
                for key, value in raw_row.items()
                if key is not None
            }
            if any(row.values()):
                rows.append(row)
        return rows


def parse_label(value: str, source: str) -> bool:
    """Перетворити текстову мітку на булеве значення."""
    normalized = value.strip().lower()
    if normalized in TRUE_VALUES:
        return True
    if normalized in FALSE_VALUES:
        return False
    raise ValueError(f"Некоректна мітка {value!r}: {source}")


def parse_score(value: str, source: str) -> float:
    """Зчитати та перевірити оцінку моделі в діапазоні [0, 1]."""
    try:
        score = float(value)
    except (TypeError, ValueError) as error:
        raise ValueError(f"Некоректна оцінка {value!r}: {source}") from error

    if not math.isfinite(score) or not 0.0 <= score <= 1.0:
        raise ValueError(
            f"Оцінка повинна бути в діапазоні від 0 до 1, отримано {value!r}: {source}"
        )
    return score


def normalize_id(value: str, source: str) -> str:
    """Нормалізувати ідентифікатор для зіставлення без урахування регістру."""
    normalized = value.strip().lower()
    if not normalized:
        raise ValueError(f"Порожній id: {source}")
    return normalized


def check_unique_ids(rows: list[dict[str, Any]], source: str) -> None:
    """Переконатися, що в одному файлі немає повторюваних ідентифікаторів."""
    seen: set[str] = set()
    duplicates: set[str] = set()

    for row in rows:
        record_id = row["id"]
        if record_id in seen:
            duplicates.add(record_id)
        seen.add(record_id)

    if duplicates:
        examples = ", ".join(sorted(duplicates)[:5])
        raise ValueError(f"Повторювані id у файлі {source}: {examples}")


def load_gold_dataset(path: Path) -> list[dict[str, Any]]:
    """Завантажити еталонні мітки з референсного CSV."""
    rows = read_csv_rows(path)
    if not rows:
        raise ValueError(f"Еталонний набір даних порожній: {path}")

    required = {"id", "expected_label"}
    for row_number, row in enumerate(rows, start=2):
        missing = required.difference(row)
        if missing:
            raise ValueError(
                f"У файлі {path} відсутні стовпці: {', '.join(sorted(missing))}"
            )
        row["id"] = normalize_id(row["id"], f"{path}, рядок {row_number}")
        row["expected_label"] = parse_label(
            row["expected_label"], f"{path}, рядок {row_number}"
        )

    check_unique_ids(rows, str(path))
    return rows


def load_model_scores(path: Path) -> list[dict[str, Any]]:
    """Завантажити оцінки моделі з CSV зі стовпцями id та result."""
    rows = read_csv_rows(path)
    if not rows:
        raise ValueError(f"Файл оцінок моделі порожній: {path}")

    required = {"id", "result"}
    for row_number, row in enumerate(rows, start=2):
        missing = required.difference(row)
        if missing:
            raise ValueError(
                f"У файлі {path} відсутні стовпці: {', '.join(sorted(missing))}"
            )
        row["id"] = normalize_id(row["id"], f"{path}, рядок {row_number}")
        row["score"] = parse_score(row["result"], f"{path}, рядок {row_number}")

    check_unique_ids(rows, str(path))
    return rows


def pair_by_id(
    gold_rows: list[dict[str, Any]],
    score_rows: list[dict[str, Any]],
    score_file: Path,
) -> list[tuple[bool, float]]:
    """Зіставити еталонні мітки й оцінки моделі за id."""
    gold_by_id = {row["id"]: row["expected_label"] for row in gold_rows}
    scores_by_id = {row["id"]: row["score"] for row in score_rows}

    gold_ids = set(gold_by_id)
    score_ids = set(scores_by_id)
    missing_scores = gold_ids - score_ids
    extra_scores = score_ids - gold_ids

    if missing_scores or extra_scores:
        raise ValueError(
            f"Набори id не збігаються у {score_file.name}. "
            f"Відсутні оцінки: {len(missing_scores)}; "
            f"зайві id: {len(extra_scores)}. "
            f"Приклади відсутніх: {sorted(missing_scores)[:5]}; "
            f"приклади зайвих: {sorted(extra_scores)[:5]}"
        )

    # Порядок відповідає еталонному файлу; фактичне зіставлення виконується за id.
    return [
        (gold_by_id[record_id], scores_by_id[record_id])
        for record_id in gold_by_id
    ]


# -----------------------------------------------------------------------------
# Обчислення метрик
# -----------------------------------------------------------------------------

def calculate_metrics(
    pairs: list[tuple[bool, float]], threshold: float
) -> dict[str, float | int]:
    """Обчислити метрики бінарної класифікації для заданого порога."""
    tp = fp = tn = fn = 0

    for expected, score in pairs:
        predicted = score >= threshold
        if expected and predicted:
            tp += 1
        elif not expected and predicted:
            fp += 1
        elif not expected and not predicted:
            tn += 1
        else:
            fn += 1

    total = tp + fp + tn + fn
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn) if tp + fn else 0.0
    f1 = (
        2 * precision * recall / (precision + recall)
        if precision + recall
        else 0.0
    )
    accuracy = (tp + tn) / total if total else 0.0

    return {
        "threshold": threshold,
        "samples": total,
        "tp": tp,
        "fp": fp,
        "tn": tn,
        "fn": fn,
        "precision": precision,
        "recall": recall,
        "f1": f1,
        "accuracy": accuracy,
    }


def build_thresholds(step: float) -> list[float]:
    """Створити послідовність порогів від 0 до 1 включно."""
    if not 0.0 < step <= 1.0:
        raise ValueError("Крок порога повинен бути більшим за 0 і не більшим за 1.")

    number_of_steps = round(1.0 / step)
    if not math.isclose(number_of_steps * step, 1.0, abs_tol=1e-9):
        raise ValueError("Крок порога повинен без остачі ділити інтервал від 0 до 1.")

    return [round(index * step, 6) for index in range(number_of_steps + 1)]


def find_best_result(metrics: list[dict[str, Any]]) -> dict[str, Any]:
    """Обрати найкращий поріг за F1, далі за Precision і більшим порогом."""
    return max(
        metrics,
        key=lambda item: (item["f1"], item["precision"], item["threshold"]),
    )


# -----------------------------------------------------------------------------
# Стиль графіків — узгоджений із build_graphs.py
# -----------------------------------------------------------------------------

def configure_plot_style() -> None:
    """Застосувати стриманий стиль, придатний для рисунків у дипломній роботі."""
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
    """Оформити осі у стилі build_graphs.py."""
    ax.set_axisbelow(True)
    ax.grid(axis="y", color="#E7ECF0", linewidth=0.8)
    ax.spines["top"].set_visible(False)
    ax.spines["right"].set_visible(False)
    ax.spines["left"].set_color("#B8C2CC")
    ax.spines["bottom"].set_color("#B8C2CC")


def ukrainian_decimal(value: float, digits: int = 2) -> str:
    """Форматувати десяткове число з комою для підписів українською."""
    return f"{value:.{digits}f}".replace(".", ",")


def create_f1_threshold_chart(
    all_metrics: dict[str, list[dict[str, Any]]],
    best_results: dict[str, dict[str, Any]],
    output_path: Path,
) -> None:
    """Побудувати порівняльний графік F1-score залежно від порога."""
    fig, ax = plt.subplots(figsize=(9.2, 5.4), constrained_layout=True)

    model_order = [model for model in MODEL_ORDER if model in all_metrics]
    model_order.extend(model for model in all_metrics if model not in model_order)
    annotation_offsets = {
        # Рознесені вертикальні позиції зменшують накладання підписів,
        # коли оптимальні пороги різних моделей розташовані близько.
        "d1": (-25, 65),
        "tev1": (-55, -75),
        "kev": (35, 38),
    }
    fallback_colors = plt.get_cmap("tab10")

    for model_index, model in enumerate(model_order):

        metrics = all_metrics[model]
        thresholds = [float(item["threshold"]) for item in metrics]
        f1_scores = [float(item["f1"]) for item in metrics]
        color = MODEL_COLORS.get(model, fallback_colors(model_index % 10))

        ax.plot(
            thresholds,
            f1_scores,
            color=color,
            label=model,
            linewidth=2.2,
            marker="o",
            markersize=2.8,
            markevery=5,
            zorder=3,
        )

        best = best_results[model]
        best_threshold = float(best["threshold"])
        best_f1 = float(best["f1"])

        ax.scatter(
            [best_threshold],
            [best_f1],
            color=color,
            edgecolor="white",
            linewidth=1.2,
            s=78,
            zorder=5,
        )
        ax.annotate(
            f"поріг {ukrainian_decimal(best_threshold)}\nF1-score = {best_f1:.1%}",
            xy=(best_threshold, best_f1),
            xytext=annotation_offsets.get(model, (9, 10)),
            textcoords="offset points",
            fontsize=8,
            color=color,
            fontweight="semibold",
            ha="left",
            va="center",
            bbox={
                "boxstyle": "round,pad=0.3",
                "facecolor": "white",
                "edgecolor": color,
                "linewidth": 0.7,
                "alpha": 0.95,
            },
            arrowprops={
                "arrowstyle": "-",
                "color": color,
                "linewidth": 0.8,
                "shrinkA": 2,
                "shrinkB": 5,
            },
            zorder=6,
        )

    ax.set_title("Залежність F1-score від порога класифікації", pad=14)
    ax.set_xlabel("Порогове значення", labelpad=8)
    ax.set_ylabel("F1-score", labelpad=8)
    ax.set_xlim(0.0, 1.0)
    ax.set_ylim(0.0, 1.20)
    x_ticks = np.arange(0.0, 1.01, 0.1)
    ax.set_xticks(x_ticks, [ukrainian_decimal(value, 1) for value in x_ticks])
    ax.yaxis.set_major_formatter(PercentFormatter(xmax=1.0, decimals=0))
    ax.set_yticks(np.arange(0.0, 1.01, 0.2))
    ax.legend(
        frameon=False,
        ncols=len(model_order),
        loc="upper center",
        bbox_to_anchor=(0.5, -0.15),
    )
    style_axes(ax)

    fig.savefig(output_path, dpi=300, bbox_inches="tight")
    plt.close(fig)



# -----------------------------------------------------------------------------
# Збереження числових результатів
# -----------------------------------------------------------------------------

def save_model_metrics(
    model_name: str,
    metrics: list[dict[str, Any]],
    output_dir: Path,
) -> None:
    """Зберегти метрики для всіх порогів окремої моделі."""
    output_path = output_dir / f"{model_name}_threshold_metrics.csv"
    fieldnames = [
        "threshold", "samples", "tp", "fp", "tn", "fn",
        "precision", "recall", "f1", "accuracy",
    ]

    with output_path.open("w", encoding="utf-8-sig", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(metrics)


def save_best_thresholds(
    best_results: dict[str, dict[str, Any]],
    output_dir: Path,
) -> None:
    """Зберегти найкращий поріг і відповідні метрики кожної моделі."""
    output_path = output_dir / "best_thresholds.csv"
    fieldnames = [
        "model", "threshold", "samples", "precision", "recall", "f1",
        "accuracy", "tp", "fp", "tn", "fn",
    ]

    with output_path.open("w", encoding="utf-8-sig", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=fieldnames)
        writer.writeheader()
        for model in MODEL_ORDER:
            if model in best_results:
                writer.writerow({"model": model, **best_results[model]})


def save_summary(
    best_results: dict[str, dict[str, Any]],
    output_dir: Path,
) -> None:
    """Зберегти коротке зведення для подальшого використання в RQ1."""
    output_path = output_dir / "threshold_analysis_summary.csv"
    fieldnames = [
        "model", "threshold", "samples", "accuracy", "precision", "recall",
        "f1", "tp", "fp", "tn", "fn",
    ]

    with output_path.open("w", encoding="utf-8-sig", newline="") as file:
        writer = csv.DictWriter(file, fieldnames=fieldnames)
        writer.writeheader()
        for model in MODEL_ORDER:
            if model in best_results:
                writer.writerow({"model": model, **best_results[model]})


# -----------------------------------------------------------------------------
# Запуск аналізу
# -----------------------------------------------------------------------------

def main() -> int:
    parser = argparse.ArgumentParser(
        description="Аналіз порогів класифікаторів System One та побудова графіків для RQ1."
    )
    parser.add_argument(
        "--dataset",
        type=Path,
        required=True,
        help="Еталонний CSV зі стовпцями id та expected_label.",
    )
    parser.add_argument(
        "--scores-dir",
        type=Path,
        required=True,
        help="Директорія з CSV-файлами оцінок моделей (id, result).",
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=Path("results"),
        help="Директорія для графіка та CSV-результатів (за замовчуванням: results).",
    )
    parser.add_argument(
        "--threshold-step",
        type=float,
        default=0.01,
        help="Крок перебору порога (за замовчуванням: 0.01).",
    )
    args = parser.parse_args()

    if not args.dataset.is_file():
        print(f"Помилка: не знайдено еталонний файл: {args.dataset}", file=sys.stderr)
        return 2
    if not args.scores_dir.is_dir():
        print(f"Помилка: не знайдено директорію оцінок: {args.scores_dir}", file=sys.stderr)
        return 2

    score_files = sorted(args.scores_dir.glob("*.csv"))
    if not score_files:
        print(f"Помилка: у директорії немає CSV-файлів: {args.scores_dir}", file=sys.stderr)
        return 2

    args.output_dir.mkdir(parents=True, exist_ok=True)

    try:
        configure_plot_style()
        gold_rows = load_gold_dataset(args.dataset)
        thresholds = build_thresholds(args.threshold_step)

        all_metrics: dict[str, list[dict[str, Any]]] = {}
        best_results: dict[str, dict[str, Any]] = {}

        for score_file in score_files:
            model_name = score_file.stem.lower()
            if model_name not in MODEL_COLORS:
                print(
                    f"Попередження: модель '{model_name}' не входить до стандартного списку "
                    f"{', '.join(MODEL_ORDER)}, але буде оброблена.",
                    file=sys.stderr,
                )

            score_rows = load_model_scores(score_file)
            pairs = pair_by_id(gold_rows, score_rows, score_file)
            model_metrics = [
                calculate_metrics(pairs, threshold)
                for threshold in thresholds
            ]
            best = find_best_result(model_metrics)

            all_metrics[model_name] = model_metrics
            best_results[model_name] = best
            save_model_metrics(model_name, model_metrics, args.output_dir)

            print(
                f"{model_name}: оптимальний поріг = {ukrainian_decimal(float(best['threshold']))}, "
                f"F1-score = {float(best['f1']):.4f}, "
                f"Precision = {float(best['precision']):.4f}, "
                f"Recall = {float(best['recall']):.4f}"
            )

        ordered_models = {
            model: all_metrics[model]
            for model in MODEL_ORDER
            if model in all_metrics
        }
        ordered_best = {
            model: best_results[model]
            for model in MODEL_ORDER
            if model in best_results
        }
        # Додаткові моделі, якщо вони є у вхідній директорії, додаються після стандартних.
        for model in all_metrics:
            if model not in ordered_models:
                ordered_models[model] = all_metrics[model]
                ordered_best[model] = best_results[model]

        create_f1_threshold_chart(
            ordered_models,
            ordered_best,
            args.output_dir / "f1_threshold_comparison.png",
        )
        save_best_thresholds(ordered_best, args.output_dir)
        save_summary(ordered_best, args.output_dir)

    except (FileNotFoundError, ValueError, csv.Error) as error:
        print(f"Помилка під час аналізу: {error}", file=sys.stderr)
        return 1

    print("\nАналіз завершено.")
    print(f"Кількість еталонних записів: {len(gold_rows)}")
    print(f"Кількість моделей: {len(all_metrics)}")
    print(f"Результати збережено в: {args.output_dir.resolve()}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

