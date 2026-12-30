package com.ttamng97.snaptranslate.databinding;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.viewbinding.ViewBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.ttamng97.snaptranslate.R;
public final class ActivityMainBinding implements ViewBinding {
    public final View rootView;
    public final TextView tvServiceStatus, tvOverlayPerm, btnClearHistory;
    public final MaterialButton btnToggleBubble, btnGrantOverlay;
    public final Spinner spinnerTargetLang, spinnerOcrScript;
    public final SwitchMaterial switchInPlace, switchAutoFlip;
    public final LinearLayout historyContainer;
    private ActivityMainBinding(View root) {
        rootView = root;
        tvServiceStatus = root.findViewById(R.id.tvServiceStatus);
        tvOverlayPerm = root.findViewById(R.id.tvOverlayPerm);
        btnToggleBubble = root.findViewById(R.id.btnToggleBubble);
        btnGrantOverlay = root.findViewById(R.id.btnGrantOverlay);
        spinnerTargetLang = root.findViewById(R.id.spinnerTargetLang);
        spinnerOcrScript = root.findViewById(R.id.spinnerOcrScript);
        switchInPlace = root.findViewById(R.id.switchInPlace);
        switchAutoFlip = root.findViewById(R.id.switchAutoFlip);
        btnClearHistory = root.findViewById(R.id.btnClearHistory);
        historyContainer = root.findViewById(R.id.historyContainer);
    }
    public View getRoot() { return rootView; }
    public static ActivityMainBinding inflate(LayoutInflater inflater) {
        return new ActivityMainBinding(inflater.inflate(R.layout.activity_main, null, false));
    }
    public static ActivityMainBinding inflate(LayoutInflater inflater, ViewGroup parent, boolean attach) {
        View root = inflater.inflate(R.layout.activity_main, parent, false);
        if (attach) parent.addView(root);
        return new ActivityMainBinding(root);
    }
}
