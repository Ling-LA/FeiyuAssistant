import unittest
from pathlib import Path
from release import decide, draft_for, read_version, MANIFEST


class ReleasePolicy(unittest.TestCase):
    def setUp(self):
        self.published = {"tag_name": "v2.10.1", "draft": False, "prerelease": False}
        self.draft = dict(self.published, draft=True, target_commitish="abc")

    def check(self, name, code):
        return decide(name, code, [self.published], lambda _: 77)

    def test_manifest(self):
        name, code = read_version(Path(MANIFEST).read_bytes())
        self.assertTrue(decide(name, code, [], lambda _: None))
        for value in [b"../tag", b"2.10;3", b"2..4", b"01.2.3"]:
            with self.assertRaises(ValueError):
                read_version(Path(MANIFEST).read_bytes().replace(name.encode(), value, 1))

    def test_monotonic(self):
        self.assertTrue(self.check("2.10.2", 78))
        self.assertTrue(self.check("2.11", 78))
        self.assertFalse(self.check("2.10.1", 77))
        for name, code in [("2.10.1", 78), ("2.10.2", 77), ("2.10.3", 76), ("2.9.9", 80)]:
            with self.assertRaises(ValueError):
                self.check(name, code)

    def test_only_empty_automation_draft_can_follow_ci_fix(self):
        empty = dict(self.draft, author={"login": "github-actions[bot]"}, assets=[], name="肥鱼助手 2.10.1")
        self.assertIs(draft_for("v2.10.1", "other", [empty]), empty)
        for other in (dict(empty, author={"login": "user"}), dict(empty, assets=[{}])):
            with self.assertRaises(ValueError):
                draft_for("v2.10.1", "other", [other])

    def test_only_resume_own_draft(self):
        self.assertEqual(self.draft, draft_for("v2.10.1", "abc", [self.draft]))
        self.assertIsNone(draft_for("v2.10.2", "abc", [self.draft]))
        for tag in (self.published, dict(self.draft, target_commitish="abc2")):
            with self.assertRaises(ValueError):
                draft_for("v2.10.1", "abc", [tag])


if __name__ == "__main__":
    unittest.main()
