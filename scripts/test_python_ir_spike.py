import unittest

from scripts.python_ir_spike import function_ir


class PythonIrSpikeTest(unittest.TestCase):
    def test_maps_for_loop_and_conditional_to_shared_ir_shape(self) -> None:
        result = function_ir(
            "def solve(values):\n"
            "    for value in values:\n"
            "        if value:\n"
            "            visit(value)\n",
            "solve",
        )

        loop = result["body"]["statements"][0]
        self.assertEqual("Loop", loop["type"])
        self.assertEqual("value", loop["header"]["inductionVariable"])
        conditional = loop["body"]["statements"][0]
        self.assertEqual("Conditional", conditional["type"])
        self.assertEqual("Call", conditional["thenBranch"]["statements"][0]["type"])

    def test_rejects_missing_or_ambiguous_function(self) -> None:
        with self.assertRaises(ValueError):
            function_ir("def solve(): pass", "missing")
        with self.assertRaises(ValueError):
            function_ir("def solve(): pass\ndef solve(x): pass", "solve")


if __name__ == "__main__":
    unittest.main()
