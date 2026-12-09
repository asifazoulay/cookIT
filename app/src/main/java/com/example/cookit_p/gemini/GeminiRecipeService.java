package com.example.cookit_p.gemini;

import android.os.Handler;
import android.os.Looper;

import com.example.cookit_p.BuildConfig;
import com.example.cookit_p.Constants;
import com.example.cookit_p.model.Recipe;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "What's in the fridge?" - sends the user's ingredients to the Gemini API with a structured
 * JSON output schema and parses the reply straight into a {@link Recipe} object
 * (with its Ingredient list and steps).
 */
public class GeminiRecipeService {

    // Key is read from local.properties through BuildConfig - never hard-coded.
    private static final String API_KEY = BuildConfig.GEMINI_API_KEY;

    // Primary model and a fallback in case the first one is busy
    private static final String[] MODELS = {"gemini-3.8-flash", "gemini-3.6-flash"};

    private static String urlFor(String model) {
        return "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
    }

    private final Gson gson = new Gson();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface RecipeCallback {
        void onSuccess(Recipe recipe);
        void onError(String message);
    }

    /**
     * @param ingredients  free text, e.g. "ביצים, עגבניות, בצל"
     * @param timeMinutes  maximum prep time
     * @param diet         diet restrictions (may be empty)
     */
    public void getRecipe(String ingredients, int timeMinutes, List<String> diet, RecipeCallback callback) {
        if (API_KEY == null || API_KEY.isEmpty()) {
            callback.onError("חסר מפתח Gemini. הוסף GEMINI_API_KEY לקובץ local.properties");
            return;
        }
        executor.execute(() -> {
            StringBuilder p = new StringBuilder();
            p.append("תציע לי מתכון בעברית שמשתמש במצרכים הבאים: ").append(ingredients)
                    .append(". זמן ההכנה המקסימלי הוא ").append(timeMinutes).append(" דקות. ")
                    .append("אפשר להוסיף מרכיבים נפוצים נוספים. ");
            if (diet != null && !diet.isEmpty()) {
                p.append("המתכון חייב להיות: ").append(String.join(", ", diet)).append(". ");
            }
            p.append("בחר קטגוריה אחת מהרשימה שבסכמה.");
            String body = buildRequestBody(p.toString());

            Exception lastError = null;
            for (String model : MODELS) {
                for (int attempt = 0; attempt < 2; attempt++) {
                    try {
                        String responseJson = sendRequest(body, model);
                        Recipe recipe = gson.fromJson(extractText(responseJson), Recipe.class);
                        if (recipe == null || recipe.getTitle() == null) {
                            throw new Exception("תשובת ה-AI לא הכילה מתכון");
                        }
                        mainHandler.post(() -> callback.onSuccess(recipe));
                        return;
                    } catch (Exception e) {
                        lastError = e;
                        String m = e.getMessage() == null ? "" : e.getMessage();
                        boolean busy = m.contains("(503)") || m.contains("(429)");
                        if (!busy) break; // other error - retrying will not help
                        try {
                            Thread.sleep(2000);
                        } catch (InterruptedException ignored) {
                        }
                    }
                }
            }

            String msg = (lastError == null || lastError.getMessage() == null)
                    ? "שגיאה לא ידועה" : lastError.getMessage();
            mainHandler.post(() -> callback.onError(msg));
        });
    }

    // ---------- Request body (with the structured JSON schema) ----------
    private String buildRequestBody(String prompt) {
        JsonObject ingredientProps = new JsonObject();
        ingredientProps.add("name", typeWithDesc("STRING", "שם המוצר"));
        ingredientProps.add("amount", typeWithDesc("STRING", "כמות, למשל 2 יחידות או 200 גרם"));
        JsonObject ingredientSchema = new JsonObject();
        ingredientSchema.addProperty("type", "OBJECT");
        ingredientSchema.add("properties", ingredientProps);

        JsonObject ingredientsArr = new JsonObject();
        ingredientsArr.addProperty("type", "ARRAY");
        ingredientsArr.addProperty("description", "רשימת המרכיבים");
        ingredientsArr.add("items", ingredientSchema);

        JsonObject stepItem = new JsonObject();
        stepItem.addProperty("type", "STRING");
        JsonObject stepsArr = new JsonObject();
        stepsArr.addProperty("type", "ARRAY");
        stepsArr.addProperty("description", "שלבי ההכנה לפי הסדר");
        stepsArr.add("items", stepItem);

        JsonObject category = typeWithDesc("STRING", "קטגוריית המתכון");
        JsonArray enumValues = new JsonArray();
        for (String c : Constants.CATEGORIES) enumValues.add(c);
        category.add("enum", enumValues);

        JsonObject recipeProps = new JsonObject();
        recipeProps.add("title", typeWithDesc("STRING", "שם המתכון"));
        recipeProps.add("prepTimeMinutes", typeWithDesc("INTEGER", "זמן הכנה בדקות"));
        recipeProps.add("category", category);
        recipeProps.add("ingredients", ingredientsArr);
        recipeProps.add("steps", stepsArr);
        JsonObject recipeSchema = new JsonObject();
        recipeSchema.addProperty("type", "OBJECT");
        recipeSchema.add("properties", recipeProps);

        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("responseMimeType", "application/json");
        generationConfig.add("responseSchema", recipeSchema);

        JsonObject part = new JsonObject();
        part.addProperty("text", prompt);
        JsonArray parts = new JsonArray();
        parts.add(part);
        JsonObject contentObj = new JsonObject();
        contentObj.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(contentObj);

        JsonObject body = new JsonObject();
        body.add("contents", contents);
        body.add("generationConfig", generationConfig);
        return body.toString();
    }

    private JsonObject typeWithDesc(String type, String description) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("description", description);
        return o;
    }

    // ---------- Sending ----------
    private String sendRequest(String body, String model) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlFor(model)).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("x-goog-api-key", API_KEY);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            InputStream stream = (code >= 200 && code < 300)
                    ? conn.getInputStream()
                    : conn.getErrorStream();
            String response = readAll(stream);

            if (code < 200 || code >= 300) {
                throw new Exception("שגיאה מהשרת (" + code + "): " + response);
            }
            return response;
        } finally {
            conn.disconnect();
        }
    }

    private String readAll(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    // ---------- Extract the text from the response ----------
    private String extractText(String responseJson) {
        JsonObject root = JsonParser.parseString(responseJson).getAsJsonObject();
        return root.getAsJsonArray("candidates")
                .get(0).getAsJsonObject()
                .getAsJsonObject("content")
                .getAsJsonArray("parts")
                .get(0).getAsJsonObject()
                .get("text").getAsString();
    }
}
