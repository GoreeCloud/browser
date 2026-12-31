"""Run with python3 android/tests/test_passkey_screen.py. No connected device needed."""
import subprocess
import unittest
from unittest.mock import patch

import screens


class PasskeyScreenTest(unittest.TestCase):
    xml = (b'<hierarchy><node package="com.goreecloud.browser.proof" '
           b'text="Your passkeys" enabled="true"/></hierarchy>')

    def read(self, xml, status=0, focus=(True, True)):
        result = subprocess.CompletedProcess([], status, stdout=xml)
        with patch.object(screens, "args") as args, patch.object(screens, "passkey_focus", side_effect=focus), \
                patch.object(subprocess, "run", return_value=result) as run:
            args.serial = "emulator-5582"
            root = screens.passkey_screen()
            run.assert_called_once()
            self.assertEqual(run.call_args.args[0][-1], "/dev/tty")
            return root

    def test_failed_dump_cannot_reuse_the_last_screen(self):
        self.assertEqual(self.read(self.xml).words(), "Your passkeys")
        self.assertIsNone(self.read(self.xml, status=1))
        self.assertIsNone(self.read(b""))
        self.assertIsNone(self.read(self.xml[:-5]))

    def test_wrong_package_or_lost_focus_rejects_the_screen(self):
        self.assertIsNone(self.read(self.xml.replace(b"browser.proof", b"browser.preview")))
        self.assertIsNone(self.read(self.xml, focus=(True, False)))


if __name__ == "__main__":
    unittest.main()
