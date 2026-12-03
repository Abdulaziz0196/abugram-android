package org.telegram.messenger;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.EditText;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * Xabarchi Pro: speak and the words appear in the message field as they are said (the phone's own speech service,
 * Google's on most phones; Uzbek or Russian by the app's language). Tap again to stop; it also stops after a pause.
 */
public class AbugramDictation {

    public interface StateListener {
        void onState(boolean listening);
    }

    private static SpeechRecognizer recognizer;
    private static StateListener listener;

    public static boolean isListening() {
        return recognizer != null;
    }

    public static void toggle(Activity activity, EditText field, StateListener stateListener) {
        if (recognizer != null) {
            stop();
            return;
        }
        if (activity == null || field == null) return;
        if (Build.VERSION.SDK_INT >= 23 && activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            Toast.makeText(activity, "Telefonda ovozni tanish xizmati yo'q (Google ilovasini o'rnating)", Toast.LENGTH_LONG).show();
            return;
        }
        final String lang = langTag();
        final CharSequence before = field.getText() == null ? "" : field.getText().toString();
        final String prefix = before.length() == 0 || before.toString().endsWith(" ") ? before.toString() : before + " ";

        SpeechRecognizer r = SpeechRecognizer.createSpeechRecognizer(activity);
        recognizer = r;
        listener = stateListener;
        r.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
            }

            @Override
            public void onBeginningOfSpeech() {
            }

            @Override
            public void onRmsChanged(float rmsdB) {
            }

            @Override
            public void onBufferReceived(byte[] buffer) {
            }

            @Override
            public void onEndOfSpeech() {
            }

            @Override
            public void onError(int error) {
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    Toast.makeText(activity, "Ovoz eshitilmadi", Toast.LENGTH_SHORT).show();
                } else if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                    Toast.makeText(activity, "Ovozni tanish uchun internet kerak", Toast.LENGTH_SHORT).show();
                }
                finish();
            }

            @Override
            public void onResults(Bundle results) {
                show(field, prefix, results);
                finish();
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                show(field, prefix, partialResults);
            }

            @Override
            public void onEvent(int eventType, Bundle params) {
            }
        });
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        try {
            r.startListening(intent);
            if (listener != null) listener.onState(true);
        } catch (Throwable e) {
            FileLog.e(e);
            finish();
        }
    }

    private static void show(EditText field, String prefix, Bundle bundle) {
        if (bundle == null) return;
        ArrayList<String> list = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty() || list.get(0) == null || list.get(0).isEmpty()) return;
        String text = prefix + list.get(0);
        field.setText(text);
        try {
            field.setSelection(text.length());
        } catch (Throwable ignore) {
        }
    }

    public static void stop() {
        SpeechRecognizer r = recognizer;
        if (r != null) {
            try {
                r.stopListening();
            } catch (Throwable ignore) {
            }
        }
        finish();
    }

    private static void finish() {
        SpeechRecognizer r = recognizer;
        recognizer = null;
        if (r != null) {
            try {
                r.destroy();
            } catch (Throwable ignore) {
            }
        }
        StateListener l = listener;
        listener = null;
        if (l != null) l.onState(false);
    }

    /** Russian when the app is in Russian, otherwise Uzbek. */
    private static String langTag() {
        try {
            String code = LocaleController.getInstance().getCurrentLocaleInfo().shortName;
            if (code != null && code.startsWith("ru")) return "ru-RU";
            if (code != null && code.startsWith("en")) return "en-US";
        } catch (Throwable ignore) {
        }
        return "uz-UZ";
    }
}
