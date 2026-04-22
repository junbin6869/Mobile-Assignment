package my.edu.utar.studyspark;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class QuoteFragment extends Fragment {


    private static final String API_URL = "https://api.api-ninjas.com/v2/randomquotes?exclude_categories=love,relationships,humor,death\n";

    private TextView tvQuoteTitle;
    private TextView tvQuoteText;
    private TextView tvAuthor;
    private TextView tvWork;
    private TextView tvStatus;
    private ProgressBar progressBar;
    private MaterialButton btnRefreshQuote;

    private final ExecutorService executorService = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_quote, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvQuoteTitle = view.findViewById(R.id.tvQuoteTitle);
        tvQuoteText = view.findViewById(R.id.tvQuoteText);
        tvAuthor = view.findViewById(R.id.tvAuthor);
        tvWork = view.findViewById(R.id.tvWork);
        tvStatus = view.findViewById(R.id.tvQuoteStatus);
        progressBar = view.findViewById(R.id.progressBarQuote);
        btnRefreshQuote = view.findViewById(R.id.btnRefreshQuote);

        btnRefreshQuote.setOnClickListener(v -> fetchQuote());

        fetchQuote();
    }

    private void fetchQuote() {
        showLoading(true);
        tvStatus.setVisibility(View.GONE);

        executorService.execute(() -> {
            HttpURLConnection connection = null;
            BufferedReader reader = null;

            try {
                URL url = new URL(API_URL);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("X-Api-Key", BuildConfig.QUOTE_API_KEY);
                connection.connect();

                int responseCode = connection.getResponseCode();
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    throw new Exception("HTTP Error: " + responseCode);
                }

                reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream())
                );

                StringBuilder responseBuilder = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    responseBuilder.append(line);
                }

                String response = responseBuilder.toString();

                JSONArray jsonArray = new JSONArray(response);
                if (jsonArray.length() == 0) {
                    throw new Exception("No quote data returned.");
                }

                JSONObject quoteObject = jsonArray.getJSONObject(0);

                String quote = quoteObject.optString("quote", "No quote available");
                String author = quoteObject.optString("author", "Unknown Author");
                String work = quoteObject.optString("work", "");

                mainHandler.post(() -> {
                    bindQuoteData(quote, author, work);
                    showLoading(false);
                });

            } catch (Exception e) {
                mainHandler.post(() -> {
                    showLoading(false);
                    showError("Oops! Something went wrong.\n" +
                            "Unable to load quote. Please try again.");
                });
            } finally {
                try {
                    if (reader != null) reader.close();
                } catch (Exception ignored) {
                }

                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    private void bindQuoteData(String quote, String author, String work) {
        tvQuoteTitle.setText("Daily Quote");
        tvQuoteText.setText("“" + quote + "”");
        tvAuthor.setText("— " + author);

        if (!TextUtils.isEmpty(work)) {
            tvWork.setVisibility(View.VISIBLE);
            tvWork.setText(work);
        } else {
            tvWork.setVisibility(View.GONE);
        }

        tvStatus.setVisibility(View.GONE);
    }

    private void showLoading(boolean isLoading) {
        progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        btnRefreshQuote.setEnabled(!isLoading);

        if (isLoading) {
            tvQuoteText.setText("");
            tvAuthor.setText("");
            tvWork.setText("");
        }
    }

    private void showError(String message) {
        tvQuoteTitle.setText("Daily Quote");
        tvQuoteText.setText("");
        tvAuthor.setText("");
        tvWork.setVisibility(View.GONE);

        tvStatus.setVisibility(View.VISIBLE);
        tvStatus.setText(message);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
    }
}