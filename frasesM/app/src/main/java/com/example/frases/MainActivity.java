package com.example.frases;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.content.ContextCompat; // añadido

import com.android.volley.NoConnectionError;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.Response;
import com.android.volley.TimeoutError;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.JsonArrayRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Random;

/**
 * Actividad principal: muestra una frase motivacional obtenida de la API de ZenQuotes.
 * Flujo:
 * 1. Usuario pulsa "Nueva frase" -> se muestra ProgressBar y se deshabilitan botones.
 * 2. Se lanza petición HTTP GET (Volley) a https://zenquotes.io/api/random.
 * 3. Respuesta: JSON Array con 1 objeto {"q":"cita", "a":"autor"}.
 * 4. Se parsea y se actualiza el TextView.
 * 5. En error se muestra mensaje acorde y se permite reintentar.
 */
public class MainActivity extends AppCompatActivity {

    private static final String API_URL = "https://zenquotes.io/api/random";

    private TextView txtQuote;
    private ProgressBar progressBar;
    private MaterialButton btnFetch;
    private MaterialButton btnShare;
    private MaterialButton btnColor;
    private SwitchMaterial switchSpanish;
    private View rootLayout;
    private RequestQueue requestQueue;
    private String lastQuote = null; // Guarda última frase para compartir.
    private String lastAuthor = null;

    private int colorIndex = 0;
    private int[] bgColors; // se inicializa en onCreate

    // Frases en español locales (q=frase, a=autor)
    private static final String[][] QUOTES_ES = new String[][]{
            {"La vida es 10% lo que te ocurre y 90% cómo reaccionas.", "Charles R. Swindoll"},
            {"El éxito es la suma de pequeños esfuerzos repetidos día tras día.", "Robert Collier"},
            {"Cree que puedes y ya estarás a mitad de camino.", "Theodore Roosevelt"},
            {"La disciplina es el puente entre metas y logros.", "Jim Rohn"},
            {"Haz lo que puedas, con lo que tengas, donde estés.", "Theodore Roosevelt"},
            {"Si puedes soñarlo, puedes lograrlo.", "Zig Ziglar"},
            {"La mejor manera de predecir el futuro es crearlo.", "Peter Drucker"},
            {"Tu actitud, no tu aptitud, determinará tu altitud.", "Zig Ziglar"},
            {"El único modo de hacer un gran trabajo es amar lo que haces.", "Steve Jobs"},
            {"No cuentes los días, haz que los días cuenten.", "Muhammad Ali"}
    };

    private static final String STATE_QUOTE = "state_quote";
    private static final String STATE_AUTHOR = "state_author";
    private static final String STATE_COLOR_INDEX = "state_color_index";
    private static final String STATE_SPANISH = "state_spanish";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Inicializar UI
        txtQuote = findViewById(R.id.txtQuote);
        progressBar = findViewById(R.id.progressBar);
        btnFetch = findViewById(R.id.btnFetch);
        btnShare = findViewById(R.id.btnShare);
        btnColor = findViewById(R.id.btnColor);
        switchSpanish = findViewById(R.id.switchSpanish);
        rootLayout = findViewById(R.id.main);

        bgColors = new int[]{
                R.color.bg1, R.color.bg2, R.color.bg3, R.color.bg4, R.color.bg5
        };

        // Cola de peticiones Volley (lifecycle de la Activity para simplicidad)
        requestQueue = Volley.newRequestQueue(this);

        // Restaurar estado
        if (savedInstanceState != null) {
            lastQuote = savedInstanceState.getString(STATE_QUOTE);
            lastAuthor = savedInstanceState.getString(STATE_AUTHOR);
            colorIndex = savedInstanceState.getInt(STATE_COLOR_INDEX, 0);
            boolean spanish = savedInstanceState.getBoolean(STATE_SPANISH, false);
            switchSpanish.setChecked(spanish);
            if (!TextUtils.isEmpty(lastQuote)) {
                String display = lastQuote + "\n\n" + getString(R.string.by_author, lastAuthor == null ? "" : lastAuthor);
                txtQuote.setText(display);
            }
        }
        applyBackgroundColor();
        updatePlaceholderIfNeeded();

        switchSpanish.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updatePlaceholderIfNeeded();
        });

        btnColor.setOnClickListener(v -> cycleBackgroundColor());

        btnFetch.setOnClickListener(v -> fetchQuote());
        btnShare.setOnClickListener(v -> shareQuote());
    }

    private void updatePlaceholderIfNeeded() {
        if (TextUtils.isEmpty(lastQuote)) {
            txtQuote.setText(switchSpanish.isChecked() ? getString(R.string.placeholder_quote_es) : getString(R.string.placeholder_quote));
        }
    }

    private void cycleBackgroundColor() {
        colorIndex = (colorIndex + 1) % bgColors.length;
        applyBackgroundColor();
    }

    private void applyBackgroundColor() {
        int colorRes = bgColors[colorIndex];
        int color = ContextCompat.getColor(this, colorRes);
        rootLayout.setBackgroundColor(color);
    }

    /**
     * Lanza la petición a la API para obtener una nueva frase.
     */
    private void fetchQuote() {
        if (switchSpanish.isChecked()) {
            // Modo offline español
            showLoading(true);
            Random r = new Random();
            int idx = r.nextInt(QUOTES_ES.length);
            lastQuote = QUOTES_ES[idx][0];
            lastAuthor = QUOTES_ES[idx][1];
            String display = lastQuote + "\n\n" + getString(R.string.by_author, lastAuthor);
            txtQuote.setText(display);
            showLoading(false);
            return;
        }

        showLoading(true);

        JsonArrayRequest request = new JsonArrayRequest(
                Request.Method.GET,
                API_URL,
                null,
                new Response.Listener<JSONArray>() {
                    @Override
                    public void onResponse(JSONArray response) {
                        try {
                            if (response.length() == 0) {
                                showError(getString(R.string.error_generic));
                                return;
                            }
                            JSONObject obj = response.getJSONObject(0);
                            String quote = obj.optString("q", "");
                            String author = obj.optString("a", "Desconocido");
                            if (TextUtils.isEmpty(quote)) {
                                showError(getString(R.string.error_parse));
                                return;
                            }
                            lastQuote = quote;
                            lastAuthor = author;
                            String authorFormatted = getString(R.string.by_author, author);
                            String display = quote + "\n\n" + authorFormatted;
                            txtQuote.setText(display);
                            showLoading(false);
                        } catch (JSONException e) {
                            showError(getString(R.string.error_parse));
                        }
                    }
                },
                new Response.ErrorListener() {
                    @Override
                    public void onErrorResponse(VolleyError error) {
                        if (error instanceof TimeoutError || error instanceof NoConnectionError) {
                            showError(getString(R.string.error_network));
                        } else {
                            showError(getString(R.string.error_generic));
                        }
                    }
                }
        );

        // Opcional: se puede ajustar timeout y reintentos con setRetryPolicy.
        requestQueue.add(request);
    }

    /**
     * Comparte la última frase obtenida usando un Intent implícito.
     */
    private void shareQuote() {
        if (TextUtils.isEmpty(lastQuote)) {
            Toast.makeText(this, R.string.placeholder_quote, Toast.LENGTH_SHORT).show();
            return;
        }
        String text = lastQuote;
        if (!TextUtils.isEmpty(lastAuthor)) {
            text += "\n" + getString(R.string.by_author, lastAuthor);
        }
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(sendIntent, getString(R.string.share_button_text)));
    }

    /**
     * Muestra/oculta progreso y bloquea botones mientras se carga.
     */
    private void showLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnFetch.setEnabled(!loading);
        btnShare.setEnabled(!loading && !TextUtils.isEmpty(lastQuote));
        btnColor.setEnabled(!loading);
        switchSpanish.setEnabled(!loading);
        if (loading) {
            txtQuote.setAlpha(0.4f);
        } else {
            txtQuote.setAlpha(1f);
        }
    }

    /**
     * Manejo unificado de errores: muestra Toast y restaura estado.
     */
    private void showError(String message) {
        showLoading(false);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_QUOTE, lastQuote);
        outState.putString(STATE_AUTHOR, lastAuthor);
        outState.putInt(STATE_COLOR_INDEX, colorIndex);
        outState.putBoolean(STATE_SPANISH, switchSpanish != null && switchSpanish.isChecked());
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Cancelar peticiones pendientes para evitar fugas si la Activity se detiene.
        if (requestQueue != null) {
            requestQueue.cancelAll(new RequestQueue.RequestFilter() {
                @Override
                public boolean apply(Request<?> request) {
                    return true; // cancelar todas
                }
            });
        }
    }
}