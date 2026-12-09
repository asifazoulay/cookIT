package com.example.cookit_p;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.util.Locale;

/** Profile tab: display name and local preferences (SharedPreferences). */
public class ProfileFragment extends Fragment {

    private PrefsManager prefs;
    private TextInputEditText etName;
    private Button btnReminderTime;
    private MaterialSwitch swReminder;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        prefs = new PrefsManager(requireContext());
        RecipeRepository repo = RecipeRepository.get();

        etName = v.findViewById(R.id.etName);
        etName.setText(prefs.getDisplayName());
        if (prefs.getDisplayName().isEmpty() && repo.uid() != null) {
            repo.getUser().addOnSuccessListener(doc -> {
                String n = doc.getString("displayName");
                if (isAdded() && n != null && String.valueOf(etName.getText()).isEmpty()) {
                    etName.setText(n);
                    prefs.setDisplayName(n);
                }
            });
        }
        v.findViewById(R.id.btnSaveName).setOnClickListener(x -> {
            String n = String.valueOf(etName.getText()).trim();
            if (n.isEmpty()) {
                toast("הכנס שם");
                return;
            }
            prefs.setDisplayName(n);
            if (repo.uid() != null) repo.updateDisplayName(n);
            toast("השם נשמר");
        });

        bindSwitch(v, R.id.swVegetarian, prefs.isVegetarian(), prefs::setVegetarian);
        bindSwitch(v, R.id.swVegan, prefs.isVegan(), prefs::setVegan);
        bindSwitch(v, R.id.swGluten, prefs.isGlutenFree(), prefs::setGlutenFree);
        bindSwitch(v, R.id.swGrid, prefs.isGridMode(), prefs::setGridMode);

        swReminder = v.findViewById(R.id.swReminder);
        btnReminderTime = v.findViewById(R.id.btnReminderTime);
        swReminder.setChecked(prefs.isReminderEnabled());
        swReminder.setOnCheckedChangeListener((b, on) -> {
            prefs.setReminderEnabled(on);
            ReminderReceiver.scheduleDaily(requireContext());
            updateTimeButton();
        });
        btnReminderTime.setOnClickListener(x -> new TimePickerDialog(requireContext(),
                (picker, h, m) -> {
                    prefs.setReminderTime(h, m);
                    ReminderReceiver.scheduleDaily(requireContext());
                    updateTimeButton();
                }, prefs.getReminderHour(), prefs.getReminderMinute(), true).show());
        updateTimeButton();
    }

    private void updateTimeButton() {
        btnReminderTime.setEnabled(prefs.isReminderEnabled());
        btnReminderTime.setText(String.format(Locale.US, "שעת התזכורת: %02d:%02d",
                prefs.getReminderHour(), prefs.getReminderMinute()));
    }

    private interface BoolSetter {
        void set(boolean value);
    }

    private void bindSwitch(View root, int id, boolean initial, BoolSetter setter) {
        MaterialSwitch sw = root.findViewById(id);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, on) -> setter.set(on));
    }

    private void toast(String s) {
        Toast.makeText(requireContext(), s, Toast.LENGTH_SHORT).show();
    }
}
