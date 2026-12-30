package hooks;
import io.qameta.allure.listener.TestLifecycleListener;
import io.qameta.allure.model.Parameter;
import io.qameta.allure.model.TestResult;
import utils.ConfigReader;

/**
 * Tags every Allure result with the browser it ran in, just before Allure writes it to disk.
 * Without this, Chrome's and Edge's run of the same scenario share one historyId,
 * and Allure shows them as ONE test with a retry instead of two results.
 * Registered in src/test/resources/META-INF/services/io.qameta.allure.listener.TestLifecycleListener
 */

public class AllureBrowserTagger implements TestLifecycleListener{
    @Override
    public void beforeTestWrite(TestResult result) {
        String browser = ConfigReader.get("browser");
        result.setHistoryId(result.getHistoryId() + "-" + browser);                  // unique history ID per browser
        result.getParameters().add(new Parameter().setName("browser").setValue(browser));
        result.setName(result.getName() + " [" + browser + "]");                    // readable in the list, against each test step
    }
}
