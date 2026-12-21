"""Regression guard: production intelligence has no paid cloud-provider wiring."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / 'app/src/main/java/com/neoplayer/app'


class OfflineIntelligenceTests(unittest.TestCase):
    def test_cloud_provider_and_deployment_removed(self):
        self.assertFalse((MAIN / 'data/media/NeoIntBackendProvider.kt').exists())
        self.assertFalse((ROOT / 'firebase.json').exists())
        self.assertFalse((ROOT / 'services/neo-int/firebase.mjs').exists())
        app = (MAIN / 'NeoPlayerApplication.kt').read_text()
        self.assertNotIn('connectedProvider', app)
        self.assertNotIn('connectedTaggingProvider', app)

    def test_offline_capabilities_remain(self):
        for name in ['NeoIntelligence.kt', 'NeoIntelligenceRepository.kt', 'SituationPlaylist.kt']:
            self.assertTrue((MAIN / 'data/media' / name).exists())
        vm = (MAIN / 'ui/viewmodel/LibraryViewModel.kt').read_text()
        self.assertIn('previewPlaylist', vm)
        self.assertIn('saveNeoMixAsPlaylist', vm)
        self.assertNotIn('fetchNeoIntTagSuggestion', vm)
