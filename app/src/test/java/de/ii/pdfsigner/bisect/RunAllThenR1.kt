package de.ii.pdfsigner.bisect

import org.junit.runner.RunWith
import org.junit.runners.Suite

@RunWith(Suite::class)
@Suite.SuiteClasses(
    de.ii.pdfsigner.FRAppWiringWitnessTest::class,
    de.ii.pdfsigner.Fr10HandleResizeWitnessTest::class,
    de.ii.pdfsigner.Fr3GraphSnapshotWitnessTest::class,
    de.ii.pdfsigner.Fr78910HarnessTest::class,
    de.ii.pdfsigner.FrPlaceEditWitnessTest::class,
    de.ii.pdfsigner.Ow89RecreationGuardWitnessTest::class,
    de.ii.pdfsigner.R2GestureWitnessTest::class,
    de.ii.pdfsigner.RExportWitnessTest::class,
    de.ii.pdfsigner.RF2DocloseWitnessTest::class,
    de.ii.pdfsigner.RWipRestoreWitnessTest::class,
    de.ii.pdfsigner.saveshare.ExportNamingTest::class,
    de.ii.pdfsigner.saveshare.SaveShareWitnessTest::class,
    de.ii.pdfsigner.ui.app.Acc3R3WitnessTest::class,
    de.ii.pdfsigner.ui.app.Acc3RepairWitnessTest::class,
    de.ii.pdfsigner.ui.app.AppGraphTest::class,
    de.ii.pdfsigner.ui.app.AppInteractionModesTest::class,
    de.ii.pdfsigner.ui.app.AppSessionStorageTest::class,
    de.ii.pdfsigner.ui.app.AppSessionWiringTest::class,
    de.ii.pdfsigner.ui.app.DocumentEngineOutcomeTest::class,
    de.ii.pdfsigner.ui.app.DocumentOpenerTest::class,
    de.ii.pdfsigner.ui.app.FreeTextDragWiringTest::class,
    de.ii.pdfsigner.ui.app.FreeTextOverlayRenderWitnessTest::class,
    de.ii.pdfsigner.ui.document.DocumentSurfaceUiTest::class,
    de.ii.pdfsigner.ui.document.FreeTextTapTypeWitnessTest::class,
    de.ii.pdfsigner.ui.document.SurfaceClipWitnessTest::class,
    de.ii.pdfsigner.ui.document.fake.FakeTileSourceTest::class,
    de.ii.pdfsigner.ui.document.real.PdfRendererTileSourceTest::class,
    de.ii.pdfsigner.ui.document.signature.Fr3PlacementSnapshotTest::class,
    de.ii.pdfsigner.ui.document.signature.SavedSignatureTest::class,
    de.ii.pdfsigner.ui.document.signature.SignatureGeometryTest::class,
    de.ii.pdfsigner.ui.document.signature.SignaturePlacementControllerTest::class,
    de.ii.pdfsigner.ui.document.signature.SignaturePlacementInputTest::class,
    de.ii.pdfsigner.ui.document.signature.SignatureStoreTest::class,
    de.ii.pdfsigner.ui.document.surface.PageJumpMathTest::class,
    de.ii.pdfsigner.ui.document.surface.SurfaceTransformTest::class,
    de.ii.pdfsigner.ui.document.surface.TileCacheTest::class,
    de.ii.pdfsigner.ui.document.surface.TileGridTest::class,
    de.ii.pdfsigner.R1WireWitnessTest::class,
)
class RunAllThenR1
