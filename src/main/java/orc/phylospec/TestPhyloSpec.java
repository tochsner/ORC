package orc.phylospec;

import org.xml.sax.SAXException;
import runner.PhyloSpecRunner;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;

public class TestPhyloSpec {

    static void main() throws IOException, ParserConfigurationException, SAXException {
        String source = """
              Alignment data = fromNexus("/Users/ochsneto/Documents/PhyloSpec/phylospec/integrations/beast3/java/src/test/java/resources/primate-mtDNA.nex")
               Tree tree ~ Yule(
                   birthRate=1.0, taxa=taxa(data)
               )
               QMatrix qMatrix = jc69()
               Vector<Rate> branchRates ~ RelaxedClock(
                    base=LogNormal(mean=1.0, logSd=2.0),
                    clockRate=20,
                    tree
               )

               Alignment alignment ~ PhyloCTMC(
                 tree, qMatrix, branchRates
               ) observed as data
        """;

        PhyloSpecRunner parser = new PhyloSpecRunner(source);
        parser.runPhyloSpec("Test2");
    }

}
