package my.edu.utar.studyspark;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import my.edu.utar.studyspark.adapter.TaskAdapter;
import my.edu.utar.studyspark.db.DatabaseHelper;
import my.edu.utar.studyspark.model.Task;

public class PlanFragment extends Fragment implements TaskAdapter.OnTaskActionListener {

    private RecyclerView recyclerView;
    private TaskAdapter adapter;
    private List<Task> taskList;
    private DatabaseHelper dbHelper;
    private GoogleCalendarHelper googleCalendarHelper;

    private FloatingActionButton fabAddTask;
    private Button btnConnectGoogleCalendar;
    private TextView tvEmpty;
    private MaterialCheckBox cbShowCompleted;

    private String currentUsername;
    private boolean showCompleted = false;

    private ActivityResultLauncher<IntentSenderRequest> authorizationLauncher;
    private GoogleCalendarHelper.AccessTokenCallback pendingAuthorizationAction;

    private static final String PREFS_NAME = "StudySparkPrefs";

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        authorizationLauncher = registerForActivityResult(
                new ActivityResultContracts.StartIntentSenderForResult(),
                result -> {
                    try {
                        AuthorizationResult authorizationResult =
                                Identity.getAuthorizationClient(requireActivity())
                                        .getAuthorizationResultFromIntent(result.getData());

                        String accessToken = authorizationResult.getAccessToken();
                        if (TextUtils.isEmpty(accessToken)) {
                            toast("Google authorization succeeded, but access token was empty.");
                            return;
                        }

                        resolveGoogleEmailAndContinue(accessToken);

                    } catch (ApiException e) {
                        String msg = "Google authorization cancelled or failed."
                                + "\nStatusCode: " + e.getStatusCode()
                                + "\nMessage: " + e.getMessage();
                        android.util.Log.e("GoogleAuth", msg, e);
                        toast(msg);
                    } catch (Exception e) {
                        toast("Failed to finish Google authorization: " + e.getMessage());
                    }
                }
        );
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_plan, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        currentUsername = prefs.getString("username", "guest");

        dbHelper = new DatabaseHelper(requireContext());
        googleCalendarHelper = new GoogleCalendarHelper(requireContext());

        recyclerView = view.findViewById(R.id.recyclerViewTasks);
        fabAddTask = view.findViewById(R.id.fabAddTask);
        btnConnectGoogleCalendar = view.findViewById(R.id.btnConnectGoogleCalendar);
        tvEmpty = view.findViewById(R.id.tvEmptyTasks);
        cbShowCompleted = view.findViewById(R.id.cbShowCompleted);

        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));

        updateGoogleCalendarButton();
        loadTasks();

        fabAddTask.setOnClickListener(v -> showTaskDialog(null));

        btnConnectGoogleCalendar.setOnClickListener(v -> {
            if (isGoogleCalendarConnected()) {
                disconnectGoogleCalendar();
            } else {
                connectGoogleCalendar();
            }
        });

        cbShowCompleted.setOnCheckedChangeListener((buttonView, isChecked) -> {
            showCompleted = isChecked;
            loadTasks();
        });
    }

    private void connectGoogleCalendar() {
        requestCalendarAccess(new GoogleCalendarHelper.AccessTokenCallback() {
            @Override
            public void onReady(String accessToken, String googleEmail) {
                saveGoogleCalendarConnection(googleEmail);
                updateGoogleCalendarButton();
                syncAllUnsyncedTasks(accessToken);
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void disconnectGoogleCalendar() {
        requestCalendarAccess(new GoogleCalendarHelper.AccessTokenCallback() {
            @Override
            public void onReady(String accessToken, String googleEmail) {
                googleCalendarHelper.revokeCalendarAccess(googleEmail, new GoogleCalendarHelper.SimpleCallback() {
                    @Override
                    public void onSuccess() {
                        clearGoogleCalendarConnection();
                        updateGoogleCalendarButton();
                        toast("Google Calendar disconnected.");
                    }

                    @Override
                    public void onError(String message) {
                        toast(message);
                    }
                });
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void requestCalendarAccess(GoogleCalendarHelper.AccessTokenCallback callback) {
        pendingAuthorizationAction = callback;

        AuthorizationRequest request = GoogleCalendarHelper.buildAuthorizationRequest();

        Identity.getAuthorizationClient(requireActivity())
                .authorize(request)
                .addOnSuccessListener(authorizationResult -> {
                    if (authorizationResult.hasResolution()) {
                        try {
                            authorizationLauncher.launch(
                                    new IntentSenderRequest.Builder(
                                            authorizationResult.getPendingIntent().getIntentSender()
                                    ).build()
                            );
                        } catch (Exception e) {
                            toast("Failed to open Google account chooser.");
                        }
                    } else {
                        String accessToken = authorizationResult.getAccessToken();
                        if (TextUtils.isEmpty(accessToken)) {
                            toast("Authorization returned no access token.");
                            return;
                        }
                        resolveGoogleEmailAndContinue(accessToken);
                    }
                })
                .addOnFailureListener(e -> {
                    String msg = "Google authorization failed";

                    if (e instanceof com.google.android.gms.common.api.ApiException) {
                        com.google.android.gms.common.api.ApiException apiException =
                                (com.google.android.gms.common.api.ApiException) e;
                        msg += "\nStatusCode: " + apiException.getStatusCode()
                                + "\nMessage: " + apiException.getMessage();
                    } else {
                        msg += "\n" + e.getClass().getSimpleName()
                                + ": " + e.getMessage();
                    }

                    android.util.Log.e("GoogleAuth", msg, e);

                    if (pendingAuthorizationAction != null) {
                        pendingAuthorizationAction.onError(msg);
                        pendingAuthorizationAction = null;
                    } else {
                        toast(msg);
                    }
                });
    }

    private void resolveGoogleEmailAndContinue(String accessToken) {
        googleCalendarHelper.fetchUserEmail(accessToken, new GoogleCalendarHelper.UserInfoCallback() {
            @Override
            public void onSuccess(String email) {
                if (pendingAuthorizationAction != null) {
                    GoogleCalendarHelper.AccessTokenCallback action = pendingAuthorizationAction;
                    pendingAuthorizationAction = null;
                    action.onReady(accessToken, email);
                }
            }

            @Override
            public void onError(String message) {
                if (pendingAuthorizationAction != null) {
                    pendingAuthorizationAction.onError(message);
                    pendingAuthorizationAction = null;
                } else {
                    toast(message);
                }
            }
        });
    }

    private void syncAllUnsyncedTasks(String accessToken) {
        List<Task> unsyncedTasks = dbHelper.getUnsyncedTasksByUser(currentUsername);

        if (unsyncedTasks.isEmpty()) {
            toast("Google Calendar connected.");
            return;
        }

        googleCalendarHelper.syncUnsyncedTasks(
                accessToken,
                unsyncedTasks,
                dbHelper,
                (successCount, failCount) -> {
                    loadTasks();

                    if (failCount == 0) {
                        toast("Google Calendar connected. Synced " + successCount + " task(s).");
                    } else {
                        toast("Connected, but some tasks failed to sync. Success: "
                                + successCount + ", Failed: " + failCount);
                    }
                }
        );
    }

    private void syncNewTaskIfConnected(Task task) {
        if (!isGoogleCalendarConnected()) {
            return;
        }

        requestCalendarAccess(new GoogleCalendarHelper.AccessTokenCallback() {
            @Override
            public void onReady(String accessToken, String googleEmail) {
                saveGoogleCalendarConnection(googleEmail);

                googleCalendarHelper.insertTaskIntoPrimaryCalendar(
                        accessToken,
                        task,
                        new GoogleCalendarHelper.EventInsertCallback() {
                            @Override
                            public void onSuccess(String eventId) {
                                task.setGoogleEventId(eventId);
                                task.setGoogleSynced(true);
                                dbHelper.markTaskSynced(task.getId(), eventId);
                                loadTasks();
                                toast("Task added and synced to Google Calendar.");
                            }

                            @Override
                            public void onError(String message) {
                                toast(message);
                            }
                        }
                );
            }

            @Override
            public void onError(String message) {
                toast(message);
            }
        });
    }

    private void loadTasks() {
        List<Task> allTasks = dbHelper.getTasksByUser(currentUsername);
        taskList = new ArrayList<>();

        for (Task task : allTasks) {
            if (showCompleted || !task.isDone()) {
                taskList.add(task);
            }
        }

        sortTasks(taskList);

        adapter = new TaskAdapter(taskList, this);
        recyclerView.setAdapter(adapter);

        if (taskList.isEmpty()) {
            if (showCompleted) {
                tvEmpty.setText("No tasks yet.");
            } else {
                tvEmpty.setText("No active tasks.\nCompleted tasks are hidden.");
            }
            tvEmpty.setVisibility(View.VISIBLE);
        } else {
            tvEmpty.setVisibility(View.GONE);
        }
    }

    private int getPriorityRank(String priority) {
        if (priority == null) return 0;

        switch (priority.trim().toLowerCase()) {
            case "high":
                return 3;
            case "medium":
                return 2;
            case "low":
                return 1;
            default:
                return 0;
        }
    }

    private void sortTasks(List<Task> tasks) {
        Collections.sort(tasks, new Comparator<Task>() {
            @Override
            public int compare(Task t1, Task t2) {
                if (t1.isDone() != t2.isDone()) {
                    return t1.isDone() ? 1 : -1;
                }

                int p1 = getPriorityRank(t1.getPriority());
                int p2 = getPriorityRank(t2.getPriority());
                if (p1 != p2) {
                    return Integer.compare(p2, p1); // High -> Medium -> Low
                }

                String d1 = t1.getDueDate() == null ? "" : t1.getDueDate();
                String d2 = t2.getDueDate() == null ? "" : t2.getDueDate();
                int deadlineCompare = d1.compareTo(d2); // nearest due date first
                if (deadlineCompare != 0) {
                    return deadlineCompare;
                }

                String title1 = t1.getTitle() == null ? "" : t1.getTitle();
                String title2 = t2.getTitle() == null ? "" : t2.getTitle();
                return title1.compareToIgnoreCase(title2);
            }
        });
    }

    @Override
    public void onEdit(Task task) {
        showTaskDialog(task);
    }

    @Override
    public void onDelete(Task task) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Task")
                .setMessage("Delete \"" + task.getTitle() + "\"?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    dbHelper.deleteTask(task.getId());
                    loadTasks();
                    toast("Task deleted");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onToggleDone(Task task, boolean isDone) {
        task.setDone(isDone);
        dbHelper.setTaskDone(task.getId(), isDone);
        loadTasks();
    }

    private void showTaskDialog(@Nullable Task existingTask) {
        boolean isEdit = (existingTask != null);

        View dialogView = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_task, null);

        EditText etTitle = dialogView.findViewById(R.id.etTaskTitle);
        EditText etSubject = dialogView.findViewById(R.id.etTaskSubject);
        EditText etDueDate = dialogView.findViewById(R.id.etTaskDueDate);
        Spinner spPriority = dialogView.findViewById(R.id.spPriority);

        ArrayAdapter<CharSequence> spinnerAdapter = ArrayAdapter.createFromResource(
                requireContext(),
                R.array.priority_levels,
                android.R.layout.simple_spinner_item
        );
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spPriority.setAdapter(spinnerAdapter);

        etDueDate.setFocusable(false);
        etDueDate.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            new DatePickerDialog(requireContext(),
                    (datePicker, year, month, day) -> {
                        String date = String.format("%04d-%02d-%02d", year, month + 1, day);
                        etDueDate.setText(date);
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)).show();
        });

        if (isEdit) {
            etTitle.setText(existingTask.getTitle());
            etSubject.setText(existingTask.getSubject());
            etDueDate.setText(existingTask.getDueDate());

            String[] priorities = getResources().getStringArray(R.array.priority_levels);
            for (int i = 0; i < priorities.length; i++) {
                if (priorities[i].equals(existingTask.getPriority())) {
                    spPriority.setSelection(i);
                    break;
                }
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(isEdit ? "Edit Task" : "Add New Task")
                .setView(dialogView)
                .setPositiveButton(isEdit ? "Save" : "Add", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(d -> {
            Button btnPositive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnPositive.setOnClickListener(v -> {
                String title = etTitle.getText().toString().trim();
                String subject = etSubject.getText().toString().trim();
                String dueDate = etDueDate.getText().toString().trim();
                String priority = spPriority.getSelectedItem().toString();

                if (title.isEmpty()) {
                    etTitle.setError("Title is required");
                    return;
                }

                if (dueDate.isEmpty()) {
                    etDueDate.setError("Please pick a due date");
                    return;
                }

                if (isEdit) {
                    existingTask.setTitle(title);
                    existingTask.setSubject(subject);
                    existingTask.setDueDate(dueDate);
                    existingTask.setPriority(priority);

                    dbHelper.updateTask(existingTask);
                    toast("Task updated");
                } else {
                    Task newTask = new Task(title, subject, dueDate, priority, currentUsername);
                    long rowId = dbHelper.addTask(newTask);

                    if (rowId == -1) {
                        toast("Failed to add task");
                        return;
                    }

                    newTask.setId((int) rowId);
                    toast("Task added");

                    syncNewTaskIfConnected(newTask);
                }

                loadTasks();
                dialog.dismiss();
            });
        });

        dialog.show();
    }

    private void updateGoogleCalendarButton() {
        if (btnConnectGoogleCalendar == null) return;
        btnConnectGoogleCalendar.setText(isGoogleCalendarConnected() ? "Disconnect" : "Sync");
    }

    private boolean isGoogleCalendarConnected() {
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(getGoogleConnectedKey(), false);
    }

    private String getConnectedGoogleEmail() {
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getString(getGoogleEmailKey(), "");
    }

    private void saveGoogleCalendarConnection(String googleEmail) {
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        prefs.edit()
                .putBoolean(getGoogleConnectedKey(), true)
                .putString(getGoogleEmailKey(), googleEmail)
                .apply();
    }

    private void clearGoogleCalendarConnection() {
        SharedPreferences prefs = requireActivity()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        prefs.edit()
                .putBoolean(getGoogleConnectedKey(), false)
                .remove(getGoogleEmailKey())
                .apply();
    }

    private String getGoogleConnectedKey() {
        return "google_calendar_connected_" + currentUsername;
    }

    private String getGoogleEmailKey() {
        return "google_calendar_email_" + currentUsername;
    }

    private void toast(String message) {
        if (!isAdded()) return;
        Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }
}