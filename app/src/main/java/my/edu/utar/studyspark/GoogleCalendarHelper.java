package my.edu.utar.studyspark;

import android.accounts.Account;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.auth.api.identity.RevokeAccessRequest;
import com.google.android.gms.common.api.Scope;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import my.edu.utar.studyspark.db.DatabaseHelper;
import my.edu.utar.studyspark.model.Task;

public class GoogleCalendarHelper {

    public interface AccessTokenCallback {
        void onReady(String accessToken, String googleEmail);
        void onError(String message);
    }

    public interface UserInfoCallback {
        void onSuccess(String email);
        void onError(String message);
    }

    public interface EventInsertCallback {
        void onSuccess(String eventId);
        void onError(String message);
    }

    public interface BatchSyncCallback {
        void onComplete(int successCount, int failCount);
    }

    public interface SimpleCallback {
        void onSuccess();
        void onError(String message);
    }

    private static final String CALENDAR_SCOPE = "https://www.googleapis.com/auth/calendar.events";
    private static final String USERINFO_EMAIL_SCOPE = "https://www.googleapis.com/auth/userinfo.email";
    private static final String USERINFO_PROFILE_SCOPE = "https://www.googleapis.com/auth/userinfo.profile";
    private static final String OPENID_SCOPE = "openid";

    private static final String USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo";
    private static final String CALENDAR_INSERT_URL = "https://www.googleapis.com/calendar/v3/calendars/primary/events";

    private final Context appContext;
    private final ExecutorService executor;
    private final Handler mainHandler;

    public GoogleCalendarHelper(Context context) {
        this.appContext = context.getApplicationContext();
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public static List<Scope> getRequiredScopes() {
        return Arrays.asList(
                new Scope(CALENDAR_SCOPE),
                new Scope(OPENID_SCOPE),
                new Scope(USERINFO_EMAIL_SCOPE),
                new Scope(USERINFO_PROFILE_SCOPE)
        );
    }

    public static AuthorizationRequest buildAuthorizationRequest() {
        return AuthorizationRequest.builder()
                .setRequestedScopes(getRequiredScopes())
                .build();
    }

    public void fetchUserEmail(String accessToken, UserInfoCallback callback) {
        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(USERINFO_URL);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(15000);
                connection.setRequestProperty("Authorization", "Bearer " + accessToken);
                connection.setRequestProperty("Accept", "application/json");

                int code = connection.getResponseCode();
                String response = readStream(code >= 200 && code < 300
                        ? connection.getInputStream()
                        : connection.getErrorStream());

                if (code < 200 || code >= 300) {
                    postUserInfoError(callback, "Failed to get Google account info: " + response);
                    return;
                }

                JSONObject json = new JSONObject(response);
                String email = json.optString("email", "").trim();

                if (email.isEmpty()) {
                    postUserInfoError(callback, "Google account email not found.");
                    return;
                }

                String finalEmail = email;
                mainHandler.post(() -> callback.onSuccess(finalEmail));

            } catch (Exception e) {
                postUserInfoError(callback, "Failed to get Google email: " + e.getMessage());
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    public void insertTaskIntoPrimaryCalendar(String accessToken,
                                              Task task,
                                              EventInsertCallback callback) {
        executor.execute(() -> {
            try {
                String eventId = insertTaskInternal(accessToken, task);
                mainHandler.post(() -> callback.onSuccess(eventId));
            } catch (Exception e) {
                mainHandler.post(() -> callback.onError("Calendar sync failed: " + e.getMessage()));
            }
        });
    }

    public void syncUnsyncedTasks(String accessToken,
                                  List<Task> tasks,
                                  DatabaseHelper dbHelper,
                                  BatchSyncCallback callback) {
        executor.execute(() -> {
            int successCount = 0;
            int failCount = 0;

            for (Task task : tasks) {
                try {
                    String eventId = insertTaskInternal(accessToken, task);
                    dbHelper.markTaskSynced(task.getId(), eventId);
                    successCount++;
                } catch (Exception e) {
                    failCount++;
                }
            }

            int finalSuccessCount = successCount;
            int finalFailCount = failCount;
            mainHandler.post(() -> callback.onComplete(finalSuccessCount, finalFailCount));
        });
    }

    public void revokeCalendarAccess(String googleEmail, SimpleCallback callback) {
        Account account = new Account(googleEmail, "com.google");

        RevokeAccessRequest request = RevokeAccessRequest.builder()
                .setAccount(account)
                .setScopes(getRequiredScopes())
                .build();

        Identity.getAuthorizationClient(appContext)
                .revokeAccess(request)
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e ->
                        callback.onError("Failed to disconnect Google Calendar: " + e.getMessage()));
    }

    private String insertTaskInternal(String accessToken, Task task) throws Exception {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(CALENDAR_INSERT_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Bearer " + accessToken);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            JSONObject eventJson = buildEventJson(task);

            OutputStream os = connection.getOutputStream();
            os.write(eventJson.toString().getBytes());
            os.flush();
            os.close();

            int code = connection.getResponseCode();
            String response = readStream(code >= 200 && code < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream());

            if (code < 200 || code >= 300) {
                throw new Exception("HTTP " + code + ": " + response);
            }

            JSONObject responseJson = new JSONObject(response);
            String eventId = responseJson.optString("id", "").trim();

            if (eventId.isEmpty()) {
                throw new Exception("Google Calendar event ID not returned.");
            }

            return eventId;

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private JSONObject buildEventJson(Task task) throws Exception {
        String startDate = task.getDueDate();
        String endDate = getNextDate(startDate);

        JSONObject start = new JSONObject();
        start.put("date", startDate);

        JSONObject end = new JSONObject();
        end.put("date", endDate);

        JSONObject event = new JSONObject();
        event.put("summary", task.getTitle());
        event.put("description", buildDescription(task));
        event.put("start", start);
        event.put("end", end);

        return event;
    }

    private String buildDescription(Task task) {
        StringBuilder sb = new StringBuilder();
        sb.append("Created from StudySpark");

        if (task.getSubject() != null && !task.getSubject().trim().isEmpty()) {
            sb.append("\nSubject: ").append(task.getSubject().trim());
        }

        if (task.getPriority() != null && !task.getPriority().trim().isEmpty()) {
            sb.append("\nPriority: ").append(task.getPriority().trim());
        }

        if (task.getUsername() != null && !task.getUsername().trim().isEmpty()) {
            sb.append("\nStudySpark User: ").append(task.getUsername().trim());
        }

        return sb.toString();
    }

    private String getNextDate(String yyyyMmDd) throws Exception {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setLenient(false);
        sdf.setTimeZone(TimeZone.getTimeZone("UTC"));

        Date date = sdf.parse(yyyyMmDd);
        if (date == null) {
            throw new Exception("Invalid due date format: " + yyyyMmDd);
        }

        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        calendar.setTime(date);
        calendar.add(Calendar.DAY_OF_MONTH, 1);

        return sdf.format(calendar.getTime());
    }

    private String readStream(InputStream inputStream) throws Exception {
        if (inputStream == null) {
            return "";
        }

        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
        StringBuilder sb = new StringBuilder();
        String line;

        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }

        reader.close();
        return sb.toString();
    }

    private void postUserInfoError(UserInfoCallback callback, String message) {
        mainHandler.post(() -> callback.onError(message));
    }
}