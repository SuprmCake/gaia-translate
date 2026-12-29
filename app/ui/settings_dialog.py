"""Settings dialog for Gaïa Translate."""

from __future__ import annotations

import os

from PySide6.QtCore import Signal
from PySide6.QtWidgets import (
    QCheckBox,
    QComboBox,
    QDialog,
    QFormLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QPushButton,
    QSpinBox,
    QVBoxLayout,
)

from app.autostart import is_autostart_enabled, set_autostart
from app.config import AppConfig, SOURCE_LANGUAGES, TARGET_LANGUAGES
from app.ui.styles import DARK_GLASS_QSS


class SettingsDialog(QDialog):
    settingsSaved = Signal()

    def __init__(self, config: AppConfig, winocr_langs: list[str], parent=None) -> None:
        super().__init__(parent)
        self.setWindowTitle("Réglages — Gaïa Translate")
        self.setStyleSheet(DARK_GLASS_QSS)
        self.setMinimumWidth(470)
        self._config = config

        layout = QVBoxLayout(self)
        layout.setContentsMargins(18, 16, 18, 16)
        layout.setSpacing(10)

        title = QLabel("Réglages Gaïa Translate")
        title.setStyleSheet("font-size: 16px; font-weight: 700; color: #F8FAFC;")
        layout.addWidget(title)

        form = QFormLayout()
        form.setSpacing(9)

        self._target_combo = QComboBox()
        for code, name in TARGET_LANGUAGES:
            self._target_combo.addItem(name, code)
        self._select_data(self._target_combo, config.target_lang)
        form.addRow("Traduire vers :", self._target_combo)

        self._secondary_combo = QComboBox()
        for code, name in TARGET_LANGUAGES:
            self._secondary_combo.addItem(name, code)
        self._select_data(self._secondary_combo, config.secondary_lang)
        form.addRow("Langue inverse (si même que la cible) :", self._secondary_combo)

        self._source_combo = QComboBox()
        for code, name in SOURCE_LANGUAGES:
            self._source_combo.addItem(name, code)
        self._select_data(self._source_combo, config.source_lang)
        form.addRow("Langue source :", self._source_combo)

        self._engine_combo = QComboBox()
        self._engine_combo.addItem("Automatique (RapidOCR + Windows OCR)", "auto")
        self._engine_combo.addItem("RapidOCR (multilingue)", "rapidocr")
        self._engine_combo.addItem("Windows OCR (rapide)", "winocr")
        self._select_data(self._engine_combo, config.ocr_engine)
        form.addRow("Moteur OCR :", self._engine_combo)

        winocr_row = QHBoxLayout()
        self._winocr_combo = QComboBox()
        self._winocr_combo.addItem("Automatique (Windows)", "auto")
        for tag in winocr_langs:
            self._winocr_combo.addItem(tag, tag)
        self._select_data(self._winocr_combo, config.winocr_lang)
        winocr_row.addWidget(self._winocr_combo, 1)

        add_lang_btn = QPushButton("+ Langue Windows")
        add_lang_btn.setToolTip("Ouvrir les paramètres Windows pour ajouter un pack OCR (japonais, coréen, français...)")
        add_lang_btn.clicked.connect(lambda: os.startfile("ms-settings:regionlanguage"))
        winocr_row.addWidget(add_lang_btn)
        form.addRow("Langue Windows OCR :", winocr_row)

        self._hk_snip = QLineEdit(config.hotkey_snip)
        self._hk_snip.setPlaceholderText("Exemple : Alt+X ou Ctrl+Alt+Q")
        form.addRow("Raccourci traduction rapide :", self._hk_snip)

        self._hk_inplace = QLineEdit(config.hotkey_inplace)
        self._hk_inplace.setPlaceholderText("Exemple : Alt+Z")
        form.addRow("Raccourci traduire par-dessus :", self._hk_inplace)

        self._hk_live = QLineEdit(config.hotkey_live)
        self._hk_live.setPlaceholderText("Exemple : Alt+W")
        form.addRow("Raccourci Live :", self._hk_live)

        self._hk_ocr = QLineEdit(config.hotkey_ocr_copy)
        self._hk_ocr.setPlaceholderText("Exemple : Alt+C")
        form.addRow("Raccourci OCR copier :", self._hk_ocr)

        self._interval_spin = QSpinBox()
        self._interval_spin.setRange(350, 3000)
        self._interval_spin.setSingleStep(100)
        self._interval_spin.setSuffix(" ms")
        self._interval_spin.setValue(config.live_interval_ms)
        form.addRow("Vitesse Live :", self._interval_spin)

        self._api_key = QLineEdit(config.api_key); self._api_key.setEchoMode(QLineEdit.Password); self._api_key.setPlaceholderText("Clé Groq gratuite (optionnel)")
        form.addRow("Clé API IA gratuite :", self._api_key)
        self._api_url = QLineEdit(config.api_base_url); form.addRow("Adresse API :", self._api_url)
        self._api_model = QLineEdit(config.api_model); form.addRow("Modèle IA :", self._api_model)
        layout.addLayout(form)

        self._flip_cb = QCheckBox("Inversion intelligente (français sélectionné → anglais)")
        self._flip_cb.setChecked(config.smart_auto_flip)
        layout.addWidget(self._flip_cb)

        self._freeze_cb = QCheckBox("Geler l’écran pendant la sélection")
        self._freeze_cb.setChecked(config.freeze_on_snip)
        layout.addWidget(self._freeze_cb)

        self._auto_copy_cb = QCheckBox("Copier automatiquement la traduction")
        self._auto_copy_cb.setChecked(config.auto_copy_translation)
        layout.addWidget(self._auto_copy_cb)

        self._expand_orig_cb = QCheckBox("Afficher le texte original OCR par défaut")
        self._expand_orig_cb.setChecked(config.show_original_expanded)
        layout.addWidget(self._expand_orig_cb)

        self._autostart_cb = QCheckBox("Démarrer Gaïa Translate avec Windows")
        self._autostart_cb.setChecked(is_autostart_enabled())
        layout.addWidget(self._autostart_cb)

        note = QLabel(
            "La zone sélectionnée n'est traitée qu'en mémoire vive, puis effacée aussitôt, sans enregistrement sur le disque.\n"
            "L'application utilise les API Windows standard et respecte les protections anti-capture (DRM/HDCP)."
        )
        note.setWordWrap(True)
        note.setStyleSheet("color: #94A3B8; font-size: 11px; padding-top: 2px;")
        layout.addWidget(note)

        btns = QHBoxLayout()
        btns.addStretch(1)
        cancel_btn = QPushButton("Annuler")
        cancel_btn.clicked.connect(self.reject)
        btns.addWidget(cancel_btn)

        save_btn = QPushButton("Enregistrer")
        save_btn.setObjectName("PrimaryBtn")
        save_btn.clicked.connect(self._save)
        btns.addWidget(save_btn)
        layout.addLayout(btns)

    @staticmethod
    def _select_data(combo: QComboBox, value: str) -> None:
        idx = combo.findData(value)
        if idx >= 0:
            combo.setCurrentIndex(idx)

    def _save(self) -> None:
        self._config.target_lang = str(self._target_combo.currentData())
        self._config.secondary_lang = str(self._secondary_combo.currentData())
        self._config.source_lang = str(self._source_combo.currentData())
        self._config.ocr_engine = str(self._engine_combo.currentData())
        self._config.winocr_lang = str(self._winocr_combo.currentData())
        self._config.hotkey_snip = self._hk_snip.text().strip() or "Alt+X"
        self._config.hotkey_inplace = self._hk_inplace.text().strip() or "Alt+Z"
        self._config.hotkey_live = self._hk_live.text().strip() or "Alt+W"
        self._config.hotkey_ocr_copy = self._hk_ocr.text().strip() or "Alt+C"
        self._config.live_interval_ms = int(self._interval_spin.value())
        self._config.api_key = self._api_key.text().strip()
        self._config.api_base_url = self._api_url.text().strip() or "https://api.groq.com/openai/v1"
        self._config.api_model = self._api_model.text().strip() or "openai/gpt-oss-20b"
        self._config.smart_auto_flip = self._flip_cb.isChecked()
        self._config.freeze_on_snip = self._freeze_cb.isChecked()
        self._config.auto_copy_translation = self._auto_copy_cb.isChecked()
        self._config.show_original_expanded = self._expand_orig_cb.isChecked()
        self._config.save()

        set_autostart(self._autostart_cb.isChecked())
        self.settingsSaved.emit()
        self.accept()
