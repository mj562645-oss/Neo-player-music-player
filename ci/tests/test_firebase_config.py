"""Keep Firebase registration aligned with the existing release identity."""
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]


class FirebaseConfigTests(unittest.TestCase):
    def test_release_registration_matches_project_and_package(self):
        config = json.loads((ROOT / 'app/src/release/google-services.json').read_text())
        self.assertEqual('neo-player-android', config['project_info']['project_id'])
        self.assertTrue(config['client'])
        for client in config['client']:
            self.assertEqual('com.neoplayer.app', client['client_info']['android_client_info']['package_name'])
        self.assertNotIn('private_key', config)
        self.assertNotEqual('service_account', config.get('type'))

    def test_release_config_is_not_used_as_debug_registration(self):
        self.assertFalse((ROOT / 'app/google-services.json').exists(),
                         'Use variant-specific Firebase registrations, not a release-only root config')
