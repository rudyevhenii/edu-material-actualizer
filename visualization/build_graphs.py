import glob
import matplotlib.pyplot as plt
import numpy as np
import os
import pandas as pd
from sklearn.metrics import accuracy_score, precision_score, recall_score, f1_score

BASE_DIR = 'src/test/resources/dev/rudyevhenii/edu_material_actualizer/systemone/datasets'
LANGUAGES = ['en', 'ua']

COLOR_EXPECTED = '#3ffc3f'
COLOR_CORRECT = '#423ffc'
BG_COLOR = '#f8f9fa'
GRID_COLOR = '#d0d5da'
TEXT_COLOR = '#2c3e50'
METRICS_BG = '#ffffff'
METRICS_EDGE = '#c9cfd6'

PREFERRED_FONTS = ['Segoe UI', 'DejaVu Sans']

VISUALIZATION_DIR = 'visualization/output'


def process_and_visualize(lang):
    lang_dir = os.path.join(BASE_DIR, lang, 'result')
    search_pattern = os.path.join(lang_dir, '*', '*.csv')
    file_paths = glob.glob(search_pattern)

    if not file_paths:
        print(f'[{lang.upper()}] Файли не знайдено за шляхом: {lang_dir}')
        return

    models_data = {}
    for path in file_paths:
        model_name = os.path.basename(os.path.dirname(path))
        df = pd.read_csv(path)
        if not {'expected_label', 'predicted_label', 'model'}.issubset(df.columns):
            print(f'[{lang.upper()}] Пропущено файл {path}: відсутні обов\'язкові колонки.')
            continue
        df['expected_label'] = df['expected_label'].astype(str).str.strip().str.lower() == 'true'
        df['predicted_label'] = df['predicted_label'].astype(str).str.strip().str.lower() == 'true'
        df['filename'] = os.path.basename(path).replace('.csv', '')
        models_data.setdefault(model_name, []).append(df)

    for model_name, dfs in models_data.items():
        df_combined = pd.concat(dfs, ignore_index=True)

        file_names = []
        total_samples = []
        correct_predictions = []

        for fname, df_file in df_combined.groupby('filename'):
            file_names.append(fname)
            total_samples.append(len(df_file))
            correct = (df_file['expected_label'] == df_file['predicted_label']).sum()
            correct_predictions.append(correct)

        y_true = df_combined['expected_label']
        y_pred = df_combined['predicted_label']
        acc = accuracy_score(y_true, y_pred)
        prec = precision_score(y_true, y_pred, zero_division=0)
        rec = recall_score(y_true, y_pred, zero_division=0)
        f1 = f1_score(y_true, y_pred, zero_division=0)

        fig, ax = plt.subplots(figsize=(14, 7))
        fig.patch.set_facecolor(BG_COLOR)
        ax.set_facecolor(BG_COLOR)

        x = np.arange(len(file_names))

        bars_exp = ax.bar(
            x, total_samples,
            width=0.7,
            label='Загальна кількість (Expected Total)',
            color=COLOR_EXPECTED,
            alpha=0.7,
            zorder=2,
            edgecolor='none',
            linewidth=0
        )

        bars_corr = ax.bar(
            x, correct_predictions,
            width=0.5,
            label='Правильно передбачено (Correct)',
            color=COLOR_CORRECT,
            alpha=0.85,
            zorder=3,
            edgecolor='none',
            linewidth=0
        )

        ax.yaxis.grid(True, color=GRID_COLOR, alpha=0.55, linewidth=0.8, zorder=0)
        ax.set_axisbelow(True)

        ax.spines['top'].set_visible(False)
        ax.spines['right'].set_visible(False)
        ax.spines['left'].set_color('#bbbbbb')
        ax.spines['bottom'].set_color('#bbbbbb')
        ax.spines['left'].set_linewidth(0.8)
        ax.spines['bottom'].set_linewidth(0.8)

        ax.set_ylabel('Кількість текстів', fontsize=12, color=TEXT_COLOR, labelpad=12)
        ax.set_title(
            f'System 1 Accuracy by File - {str(model_name).upper()} ({lang.upper()})',
            fontsize=17, fontweight='bold', color=TEXT_COLOR, pad=18, loc='left'
        )

        ax.set_xticks(x)
        display_labels = []
        for name in file_names:
            if len(name) > 22:
                short_name = name[:15] + '...' + name[-5:]
                display_labels.append(short_name)
            else:
                display_labels.append(name)
        ax.set_xticklabels(display_labels, rotation=45, ha='right', fontsize=9, color=TEXT_COLOR)

        ax.legend(
            loc='upper left',
            frameon=False,
            fontsize=10,
            labelcolor=TEXT_COLOR,
            handlelength=1.6,
            handleheight=0.5,
            borderaxespad=0.5
        )

        metrics_text = (
            f'Model: {model_name}\n'
            f'Lang:  {lang.upper()}\n'
            f'Total rows: {len(df_combined)}\n'
            f'-------------------\n'
            f'Accuracy:  {acc:.2%}\n'
            f'Precision: {prec:.2%}\n'
            f'Recall:    {rec:.2%}\n'
            f'F1-Score:  {f1:.2%}'
        )
        props = dict(
            boxstyle='round,pad=0.7',
            facecolor=METRICS_BG,
            alpha=0.97,
            edgecolor=METRICS_EDGE,
            linewidth=1.2
        )
        txt = ax.text(
            1.02, 0.5, metrics_text,
            transform=ax.transAxes,
            fontsize=11,
            verticalalignment='center',
            bbox=props,
            family=PREFERRED_FONTS,
            color=TEXT_COLOR,
            zorder=5
        )

        plt.subplots_adjust(left=0.06, right=0.78, top=0.90, bottom=0.26)

        safe_model_name = str(model_name).replace(':', '_').replace('/', '_')
        output_dir = os.path.join(VISUALIZATION_DIR, safe_model_name)
        os.makedirs(output_dir, exist_ok=True)
        plot_filename = os.path.join(output_dir, f'graph_{safe_model_name}_{lang}.png')
        plt.savefig(plot_filename, dpi=200, facecolor=fig.get_facecolor(), bbox_inches='tight', pad_inches=0.2)
        print(f'[{lang.upper()}] Графік для моделі {model_name} збережено як {plot_filename}')
        plt.close(fig)


if __name__ == '__main__':
    for language in LANGUAGES:
        lang_dir = os.path.join(BASE_DIR, language)
        if os.path.exists(lang_dir):
            process_and_visualize(language)
        else:
            print(f'[{language.upper()}] Папку не знайдено за шляхом {lang_dir}')
