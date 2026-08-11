package orc.phylospec;

import org.phylospec.tiling.EngineSpecGenerator;

import java.io.IOException;
import java.util.List;

/**
 * Generates the ORC engine specification and writes it to the generated folder.
 */
public class CreateEngineSpecification {

    static void main() throws IOException {
        EngineSpecGenerator.writeEngineSpecification(
                new ORCTileLibrary(),
                "orc",
                "1.3.1",
                List.of("beast2"),
                "Open BEAUTI and install ORC with File -> Manage Packages.",
                "https://github.com/jordandouglas/ORC/"
        );
    }

}
