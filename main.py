"""Gaïa Translate desktop application entrypoint."""

from __future__ import annotations

import ctypes
import sys

from PySide6.QtCore import Qt
from PySide6.QtWidgets import QApplication, QMessageBox

from app.ui.tray_app import SnapTranslateController

ERROR_ALREADY_EXISTS = 183


def _acquire_single_instance_mutex():
    mutex = ctypes.windll.kernel32.CreateMutexW(None, False, "Gaïa Translate_SingleInstance_Mutex")
    if ctypes.windll.kernel32.GetLastError() == ERROR_ALREADY_EXISTS:
        return None
    return mutex


def main() -> int:
    mutex = _acquire_single_instance_mutex()
    app = QApplication(sys.argv)
    app.setApplicationName("Gaïa Translate")
    app.setQuitOnLastWindowClosed(False)

    if mutex is None:
        QMessageBox.information(
            None,
            "Gaïa Translate est déjà lancé",
            "Gaïa Translate est déjà lancé près de l’horloge Windows.\n"
            "Alt+X pour traduire une zone, Alt+W pour le cadre Live, Alt+T pour traduire ta réponse.",
        )
        return 0

    controller = SnapTranslateController(app)
    # Keep reference alive for the lifetime of the app
    app._snap_controller = controller  # type: ignore[attr-defined]
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
