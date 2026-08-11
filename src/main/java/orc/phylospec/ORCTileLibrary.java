package orc.phylospec;

import beastconfig.BEASTState;
import org.phylospec.tiling.TileLibrary;
import org.phylospec.tiling.tiles.CandidateTile;

import java.util.List;

public class ORCTileLibrary extends TileLibrary<BEASTState> {

    @Override
    public List<CandidateTile<BEASTState>> getTiles() {
        return List.of(new RelaxedClockTile());
    }
    
}
