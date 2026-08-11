package orc.phylospec;

import beast.base.evolution.tree.Tree;
import beast.base.inference.operator.kernel.KernelDistribution;
import beast.base.spec.domain.NonNegativeReal;
import beast.base.spec.domain.PositiveReal;
import beast.base.spec.evolution.branchratemodel.UCRelaxedClockModel;
import beast.base.spec.evolution.operator.AdaptableOperatorSampler;
import beast.base.spec.evolution.operator.UpDownOperator;
import beast.base.spec.inference.distribution.IID;
import beast.base.spec.inference.distribution.ScalarDistribution;
import beast.base.spec.inference.operator.ScaleOperator;
import beast.base.spec.inference.parameter.RealScalarParam;
import beast.base.spec.inference.parameter.RealVectorParam;
import beast.base.spec.type.RealScalar;
import beastconfig.BEASTState;
import orc.consoperators.InConstantDistanceOperator;
import orc.consoperators.SimpleDistance;
import orc.consoperators.SmallPulley;
import orc.ner.NEROperator_dAE_dBE_dCE;
import orc.operators.SampleFromPriorOperator;
import org.phylospec.ast.Expr;
import org.phylospec.tiling.TypeToken;
import org.phylospec.tiling.errors.TileApplicationError;
import org.phylospec.tiling.tiles.GeneratorTile;
import org.phylospec.tiling.tiles.TilePriority;
import tiling.BoundDistribution;
import tiling.UnboundDistribution;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

public class RelaxedClockTile extends GeneratorTile<UCRelaxedClockModel, BEASTState> {

    @Override
    public String getPhyloSpecGeneratorName() {
        return "RelaxedClock";
    }

    @Override
    public TilePriority getPriority() {
        return TilePriority.CUSTOM;
    }

    GeneratorTileInput<RealScalarParam<PositiveReal>, BEASTState> clockRateInput =
            new GeneratorTileInput<>("clockRate");
    GeneratorTileInput<BoundDistribution<? extends RealScalarParam<? extends PositiveReal>, ? extends ScalarDistribution<? extends RealScalar<? extends PositiveReal>, Double>>, BEASTState> baseInput = new GeneratorTileInput<>(
            "base"
    );
    GeneratorTileInput<Tree, BEASTState> treeInput = new GeneratorTileInput<>("tree");

    @Override
    protected UCRelaxedClockModel applyTile(BEASTState beastState, IdentityHashMap<Expr.Variable, Integer> indexVariables) {
        UnboundDistribution<? extends RealScalarParam<? extends PositiveReal>, ? extends ScalarDistribution<? extends RealScalar<? extends PositiveReal>, Double>> base = this.baseInput.apply(beastState, indexVariables);
        RealScalarParam<PositiveReal> clockRate = this.clockRateInput.apply(beastState, indexVariables);
        Tree tree = this.treeInput.apply(beastState, indexVariables);

        // make sure that the distribution has mean rate 1.0

        beastState.initBEASTObject(base.distribution);
        if (1E-6 < Math.abs(base.distribution.getMean() - 1.0)) {
            throw new TileApplicationError(
                    this.getRootNode(),
                    "Base distribution used for the relaxed clock should have a mean of 1.0. You use a distribution with mean " + base.distribution.getMean() + ".",
                    "Use a distribution with mean 1.0.",
                    List.of("LogNormal(mean=1.0, logSd=0.1)")
            );
        }

        // init the continuous branch rates

        String id = this.getId("branchRates", indexVariables, "");

        int numBranches = 2 * tree.getTaxaNames().length - 2;
        double[] rateArray = new double[numBranches];
        Arrays.fill(rateArray, 1.0);
        RealVectorParam<NonNegativeReal> rates = new RealVectorParam<>(rateArray, NonNegativeReal.INSTANCE);
        beastState.addStateNode(rates, new TypeToken<RealVectorParam<NonNegativeReal>>() {}, id);

        // the branch rates are iid draws from the base distribution

        IID<RealVectorParam<NonNegativeReal>, RealScalar<? extends NonNegativeReal>, Double> ratePrior =
                new IID<>(rates, base.distribution);
        beastState.addPriorDistribution(rates, ratePrior, id + "_prior");

        // init the relaxed clock

        UCRelaxedClockModel relaxedClockModel = new UCRelaxedClockModel();
        // TODO: use type safe version of these
        relaxedClockModel.rateDistInput.setValue(base.distribution, relaxedClockModel);
        relaxedClockModel.rateInput.setValue(rates, relaxedClockModel);
        beastState.setInput(relaxedClockModel, relaxedClockModel.meanRateInput, clockRate);
        beastState.setInput(relaxedClockModel, relaxedClockModel.treeInput, tree);

        // init the operators

        // scale the clock rate

        ScaleOperator clockRateScaler = new ScaleOperator();
        beastState.setInput(clockRateScaler, clockRateScaler.parameterInput, clockRate);
        beastState.setInput(clockRateScaler, clockRateScaler.scaleFactorInput, 0.5);
        beastState.setInput(clockRateScaler, clockRateScaler.m_pWeight, 3.0);
        beastState.addOperator(clockRateScaler, clockRate);

        // up the clock rate, down the tree

        UpDownOperator upDownOperator = new UpDownOperator();
        beastState.setInput(upDownOperator, upDownOperator.upInput, List.of(clockRate));
        beastState.setInput(upDownOperator, upDownOperator.downInput, List.of(tree));
        beastState.setInput(upDownOperator, upDownOperator.scaleFactorInput, 0.75);
        beastState.setInput(upDownOperator, upDownOperator.m_pWeight, 3.0);
        beastState.addOperator(upDownOperator, Set.of(clockRate, tree));

        // root node and incident branch rates

        KernelDistribution.Bactrian rootKernel = new KernelDistribution.Bactrian();
        beastState.setInput(rootKernel, rootKernel.windowSizeInput, 0.95);

        SimpleDistance simpleDistance = new SimpleDistance();
        beastState.setInput(simpleDistance, simpleDistance.twindowSizeInput, 0.005);
        beastState.setInput(simpleDistance, simpleDistance.treeInput, tree);
        beastState.setInput(simpleDistance, simpleDistance.clockModelInput, relaxedClockModel);
        beastState.setInput(simpleDistance, simpleDistance.rateInput, rates);
        beastState.setInput(simpleDistance, simpleDistance.proposalKernelInput, rootKernel);
        beastState.setInput(simpleDistance, simpleDistance.m_pWeight, 1.0);

        SmallPulley smallPulley = new SmallPulley();
        beastState.setInput(smallPulley, smallPulley.dwindowSizeInput, 0.005);
        beastState.setInput(smallPulley, smallPulley.treeInput, tree);
        beastState.setInput(smallPulley, smallPulley.clockModelInput, relaxedClockModel);
        beastState.setInput(smallPulley, smallPulley.rateInput, rates);
        beastState.setInput(smallPulley, smallPulley.proposalKernelInput, rootKernel);
        beastState.setInput(smallPulley, smallPulley.m_pWeight, 1.0);

        AdaptableOperatorSampler ratesRootSampler = new AdaptableOperatorSampler();
        beastState.setInput(ratesRootSampler, ratesRootSampler.paramInput, List.of(rates));
        beastState.setInput(ratesRootSampler, ratesRootSampler.treeInput, List.of(tree));
        beastState.setInput(ratesRootSampler, ratesRootSampler.operatorsInput, List.of(simpleDistance, smallPulley));
        beastState.setInput(ratesRootSampler, ratesRootSampler.m_pWeight, 1.0);
        beastState.addOperator(ratesRootSampler, rates);

        // internal nodes and branch rates

        KernelDistribution.Bactrian internalKernel = new KernelDistribution.Bactrian();
        beastState.setInput(internalKernel, internalKernel.windowSizeInput, 0.95);

        InConstantDistanceOperator internalNodesOperator = new InConstantDistanceOperator();
        beastState.setInput(internalNodesOperator, internalNodesOperator.twindowSizeInput, 0.005);
        beastState.setInput(internalNodesOperator, internalNodesOperator.treeInput, tree);
        beastState.setInput(internalNodesOperator, internalNodesOperator.clockModelInput, relaxedClockModel);
        beastState.setInput(internalNodesOperator, internalNodesOperator.rateInput, rates);
        beastState.setInput(internalNodesOperator, internalNodesOperator.proposalKernelInput, internalKernel);
        beastState.setInput(internalNodesOperator, internalNodesOperator.m_pWeight, 1.0);

        ScaleOperator ratesScaler = new ScaleOperator();
        beastState.setInput(ratesScaler, ratesScaler.parameterInput, rates);
        beastState.setInput(ratesScaler, ratesScaler.scaleFactorInput, 0.5);
        beastState.setInput(ratesScaler, ratesScaler.kernelDistributionInput, internalKernel);
        beastState.setInput(ratesScaler, ratesScaler.m_pWeight, 1.0);

        SampleFromPriorOperator ratesSampleFromPrior = new SampleFromPriorOperator();
        beastState.setInput(ratesSampleFromPrior, ratesSampleFromPrior.paramInput, rates);
        beastState.setInput(ratesSampleFromPrior, ratesSampleFromPrior.npInput, 1.0);
        beastState.setInput(ratesSampleFromPrior, ratesSampleFromPrior.priorInput, ratePrior);
        beastState.setInput(ratesSampleFromPrior, ratesSampleFromPrior.m_pWeight, 1.0);

        AdaptableOperatorSampler ratesInternalSampler = new AdaptableOperatorSampler();
        beastState.setInput(ratesInternalSampler, ratesInternalSampler.paramInput, List.of(rates));
        beastState.setInput(ratesInternalSampler, ratesInternalSampler.treeInput, List.of(tree));
        beastState.setInput(ratesInternalSampler, ratesInternalSampler.operatorsInput,
                List.of(internalNodesOperator, ratesScaler, ratesSampleFromPrior));
        beastState.setInput(ratesInternalSampler, ratesInternalSampler.m_pWeight, 20.0);
        beastState.addOperator(ratesInternalSampler, rates);

        // narrow exchange rates operator

        NEROperator_dAE_dBE_dCE nerOperator = new NEROperator_dAE_dBE_dCE();
        beastState.setInput(nerOperator, nerOperator.treeInput, tree);
        beastState.setInput(nerOperator, nerOperator.rateInput, rates);
        beastState.setInput(nerOperator, nerOperator.m_pWeight, 5.0);
        beastState.addOperator(nerOperator, Set.of(tree, rates));

        return relaxedClockModel;
    }

}
