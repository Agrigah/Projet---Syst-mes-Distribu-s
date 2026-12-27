import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.engine.TestExecutionResult;
import java.io.PrintWriter;
class RunTelegramTests {
 public static void main(String[] args) {
  var request = LauncherDiscoveryRequestBuilder.request().selectors(
   DiscoverySelectors.selectClass("com.ebank.credittelegram.TelegramFlowTest"),
   DiscoverySelectors.selectClass("com.ebank.credittelegram.NaturalLanguageFlowTest")).build();
  var launcher = LauncherFactory.create();
  var results = new SummaryGeneratingListener();
  launcher.registerTestExecutionListeners(results, new TestExecutionListener() {
   public void executionFinished(TestIdentifier id, TestExecutionResult result) {
    if(id.isTest()) System.out.println(result.getStatus() + " | " + id.getDisplayName());
   }
  });
  launcher.execute(request);
  var summary=results.getSummary();
  summary.printTo(new PrintWriter(System.out,true));
  summary.printFailuresTo(new PrintWriter(System.out,true));
  if(summary.getTestsFailedCount()>0 || summary.getTestsFoundCount()!=7) System.exit(1);
 }
}
