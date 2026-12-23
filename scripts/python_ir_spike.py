"""Small Python AST adapter used to sanity-check the shared CodeSense IR shape."""

from __future__ import annotations

import argparse
import ast
import json
from pathlib import Path
from typing import Any


def function_ir(source: str, function_name: str) -> dict[str, Any]:
    module = ast.parse(source)
    functions = [node for node in ast.walk(module)
                 if isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef))
                 and node.name == function_name]
    if not functions:
        raise ValueError(f"No function named {function_name!r}")
    if len(functions) != 1:
        raise ValueError(f"Function name {function_name!r} is ambiguous")
    return {"name": function_name, "body": _block(functions[0].body)}


def _block(statements: list[ast.stmt]) -> dict[str, Any]:
    return {"type": "Block", "statements": [_statement(node) for node in statements]}


def _statement(node: ast.stmt) -> dict[str, Any]:
    if isinstance(node, ast.For):
        target = ast.unparse(node.target)
        return {
            "type": "Loop",
            "body": _block(node.body),
            "bound": None,
            "hasEarlyExit": _has_exit(node.body),
            "header": {
                "inductionVariable": target,
                "initialization": None,
                "condition": f"{target} in {ast.unparse(node.iter)}",
                "update": None,
                "monotonicity": "UNKNOWN",
            },
        }
    if isinstance(node, ast.While):
        return {
            "type": "Loop",
            "body": _block(node.body),
            "bound": None,
            "hasEarlyExit": _has_exit(node.body),
            "header": None,
        }
    if isinstance(node, ast.If):
        return {
            "type": "Conditional",
            "condition": ast.unparse(node.test),
            "thenBranch": _block(node.body),
            "elseBranch": _block(node.orelse) if node.orelse else None,
        }
    if isinstance(node, ast.Expr) and isinstance(node.value, ast.Call):
        call = node.value
        return {
            "type": "Call",
            "target": ast.unparse(call.func),
            "arguments": [ast.unparse(argument) for argument in call.args],
        }
    return {"type": "Operation", "kind": "WORK", "description": type(node).__name__}


def _has_exit(statements: list[ast.stmt]) -> bool:
    return any(isinstance(item, (ast.Break, ast.Return))
               for statement in statements for item in ast.walk(statement))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("--function", required=True)
    args = parser.parse_args()
    try:
        result = function_ir(args.source.read_text(encoding="utf-8"), args.function)
    except (OSError, SyntaxError, ValueError) as error:
        parser.error(str(error))
    print(json.dumps(result, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
