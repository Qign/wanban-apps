import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/** Read values that ConstantValue attributes cannot describe. No Android calls. */
public final class SdkArrayValues {
    public static void main(String[] args) throws Exception {
        Class<?> type = Class.forName("tv.wanban.sdk.InputActions");
        Map<String, String> values = new TreeMap<>();
        for (Field field : type.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String[].class) {
                values.put(field.getName(), Arrays.toString((String[]) field.get(null)));
            }
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            System.out.println(entry.getKey() + "=" + entry.getValue());
        }
    }
}
