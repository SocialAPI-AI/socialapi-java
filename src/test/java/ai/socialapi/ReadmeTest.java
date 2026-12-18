package ai.socialapi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReadmeTest {
  // Each Java example of the README is a whole source file.
  private static final Pattern EXAMPLE =
      Pattern.compile("```java\\R(.*?class (\\w+).*?)```", Pattern.DOTALL);

  @Test
  void examplesCompile(@TempDir Path dir) throws Exception {
    Matcher example = EXAMPLE.matcher(Files.readString(Path.of("README.md")));
    int count = 0;
    while (example.find()) {
      count++;
      Path source = Files.writeString(dir.resolve(example.group(2) + ".java"), example.group(1));
      int exitCode =
          ToolProvider.getSystemJavaCompiler()
              .run(
                  null, null, null,
                  "-cp", System.getProperty("java.class.path"),
                  "-d", dir.toString(),
                  source.toString());
      assertEquals(0, exitCode, example.group(1));
    }
    assertTrue(count >= 2, "README.md has " + count + " Java examples");
  }
}
