import io
import socket
import time
import unittest
from types import SimpleNamespace
from unittest.mock import patch

import kalki_desktop_agent as agent


class HandlerHarness:
    """In-process HTTP handler double; action launches are always mocked."""

    def __init__(self):
        self.server = SimpleNamespace(agent_state=agent.AgentState())
        self.server.agent_state.pair_code = "01234567"
        self.server.agent_state.code_expires_at = time.monotonic() + agent.PAIR_CODE_TTL
        self.headers = {"Origin": agent.ALLOWED_ORIGIN}
        self.responses = []
        self.path = "/"

    def _trusted_origin(self):
        return self.headers.get("Origin", "") == agent.ALLOWED_ORIGIN

    def _host_is_loopback(self):
        return True

    @property
    def state(self):
        return self.server.agent_state

    def _send_json(self, status, payload):
        self.responses.append((status, payload))


class CommandAllowlistTests(unittest.TestCase):
    def test_windows_actions_are_fixed_commands(self):
        self.assertEqual(agent.command_for_action("calculator", "Windows"), ["calc.exe"])
        self.assertEqual(agent.command_for_action("notes", "Windows"), ["notepad.exe"])

    def test_mac_actions_are_fixed_commands(self):
        self.assertEqual(agent.command_for_action("calculator", "Darwin"), ["/usr/bin/open", "-a", "Calculator"])
        self.assertEqual(agent.command_for_action("notes", "Darwin"), ["/usr/bin/open", "-a", "TextEdit"])

    def test_unknown_action_is_rejected(self):
        with self.assertRaises(ValueError):
            agent.command_for_action("run shell", "Windows")
        with self.assertRaises(ValueError):
            agent.launch_app("/tmp/anything")

    def test_launch_never_uses_a_shell(self):
        with patch.object(agent.platform, "system", return_value="Windows"):
            with patch.object(agent.subprocess, "Popen") as popen:
                agent.launch_app("calculator")
        args, kwargs = popen.call_args
        self.assertEqual(args[0], ["calc.exe"])
        self.assertIs(kwargs["shell"], False)

    def test_unknown_os_app_is_unavailable(self):
        with self.assertRaises(ValueError):
            agent.command_for_action("calculator", "Plan9")

    def test_linux_uses_only_known_installed_launchers(self):
        with patch.object(agent.shutil, "which", side_effect=lambda name: "/usr/bin/kcalc" if name == "kcalc" else None):
            self.assertEqual(agent.command_for_action("calculator", "Linux"), ["/usr/bin/kcalc"])


class LocalAgentProtocolTests(unittest.TestCase):
    def setUp(self):
        self.handler = HandlerHarness()

    def pair(self, code="01234567"):
        agent.Handler._pair(self.handler, {"code": code})
        return self.handler.responses[-1]

    def test_origin_and_host_allow_lists_are_exact(self):
        self.handler.headers["Origin"] = agent.ALLOWED_ORIGIN
        self.handler.headers["Host"] = f"127.0.0.1:{agent.PORT}"
        self.assertTrue(agent.Handler._trusted_origin(self.handler))
        self.assertTrue(agent.Handler._host_is_loopback(self.handler))
        self.handler.headers["Host"] = f"localhost:{agent.PORT}"
        self.assertFalse(agent.Handler._host_is_loopback(self.handler))
        self.handler.headers["Origin"] = "https://attacker.example"
        self.assertFalse(agent.Handler._trusted_origin(self.handler))

    def test_wrong_origin_cannot_pair(self):
        self.handler.headers["Origin"] = "https://attacker.example"
        self.handler.path = "/v1/pair"
        agent.Handler.do_POST(self.handler)
        self.assertEqual(self.handler.responses[-1][0], 403)
        self.assertIsNone(self.handler.state.session_token)

    def test_pairing_auth_allowlist_and_disconnect(self):
        status, data = self.pair()
        self.assertEqual(status, 200)
        token = data["token"]

        self.handler.headers.pop("Authorization", None)
        agent.Handler._command(self.handler, {"action": "calculator"})
        self.assertEqual(self.handler.responses[-1][0], 401)

        self.handler.headers["Authorization"] = f"Bearer {token}"
        agent.Handler._command(self.handler, {"action": "run shell"})
        self.assertEqual(self.handler.responses[-1][0], 400)

        with patch.object(agent, "launch_app", return_value="Opened Calculator.") as launch:
            agent.Handler._command(self.handler, {"action": "calculator"})
        self.assertEqual(self.handler.responses[-1][0], 200)
        self.assertEqual(self.handler.responses[-1][1]["message"], "Opened Calculator.")
        launch.assert_called_once_with("calculator")

        with patch("builtins.print"):
            agent.Handler._disconnect(self.handler)
        self.assertEqual(self.handler.responses[-1][0], 200)
        self.assertIsNone(self.handler.state.session_token)
        agent.Handler._command(self.handler, {"action": "calculator"})
        self.assertEqual(self.handler.responses[-1][0], 401)

    def test_request_body_requires_limited_json(self):
        body = b'{"action":"calculator"}'
        self.handler.headers.update({"Content-Type": "application/json", "Content-Length": str(len(body))})
        self.handler.rfile = io.BytesIO(body)
        self.assertEqual(agent.Handler._read_json(self.handler), {"action": "calculator"})
        self.handler.headers["Content-Length"] = str(agent.MAX_BODY_BYTES + 1)
        with self.assertRaises(ValueError):
            agent.Handler._read_json(self.handler)

    def test_pairing_code_is_one_use(self):
        self.assertEqual(self.pair()[0], 200)
        agent.Handler._pair(self.handler, {"code": "01234567"})
        self.assertEqual(self.handler.responses[-1][0], 409)

    def test_pairing_stops_after_five_wrong_attempts(self):
        for _ in range(5):
            agent.Handler._pair(self.handler, {"code": "99999999"})
            self.assertEqual(self.handler.responses[-1][0], 401)
        agent.Handler._pair(self.handler, {"code": "01234567"})
        status, data = self.handler.responses[-1]
        self.assertEqual(status, 429)
        self.assertEqual(data["message"], "Too many wrong codes. Restart the agent for a new code.")
        self.assertNotIn("expired", data["message"])
        self.assertIsNone(self.handler.state.session_token)

    def test_expired_pairing_code_is_rejected(self):
        self.handler.state.code_expires_at = time.monotonic() - 1
        agent.Handler._pair(self.handler, {"code": "01234567"})
        self.assertEqual(self.handler.responses[-1][0], 410)

    def test_new_code_from_terminal_revokes_old_token(self):
        status, data = self.pair()
        self.assertEqual(status, 200)
        old_token = data["token"]
        agent.Handler._pair(self.handler, {"code": "01234567"})
        self.assertEqual(self.handler.responses[-1][0], 409)
        self.assertIn("type n", self.handler.responses[-1][1]["message"])

        reply = agent.handle_console_command(self.handler.state, "n\n")
        new_code = self.handler.state.pair_code
        self.assertRegex(new_code, r"^\d{8}$")
        self.assertIn(new_code, reply)
        self.assertIsNone(self.handler.state.session_token)

        # The old page's token no longer works; the old code does not either.
        self.handler.headers["Authorization"] = f"Bearer {old_token}"
        agent.Handler._command(self.handler, {"action": "calculator"})
        self.assertEqual(self.handler.responses[-1][0], 401)
        if new_code != "01234567":
            agent.Handler._pair(self.handler, {"code": "01234567"})
            self.assertEqual(self.handler.responses[-1][0], 401)
        agent.Handler._pair(self.handler, {"code": new_code})
        self.assertEqual(self.handler.responses[-1][0], 200)
        self.assertNotEqual(self.handler.responses[-1][1]["token"], old_token)

    def test_new_code_after_expiry_resets_attempts_and_expiry(self):
        self.handler.state.code_expires_at = time.monotonic() - 1
        self.handler.state.pair_attempts = 5
        agent.Handler._pair(self.handler, {"code": "01234567"})
        self.assertEqual(self.handler.responses[-1][0], 410)
        self.assertIn("type n", self.handler.responses[-1][1]["message"])
        agent.handle_console_command(self.handler.state, "new")
        self.assertEqual(self.handler.state.pair_attempts, 0)
        self.assertGreater(self.handler.state.code_expires_at, time.monotonic() + agent.PAIR_CODE_TTL - 5)
        agent.Handler._pair(self.handler, {"code": self.handler.state.pair_code})
        self.assertEqual(self.handler.responses[-1][0], 200)

    def test_console_ignores_other_input(self):
        before = self.handler.state.pair_code
        self.assertIsNone(agent.handle_console_command(self.handler.state, "   "))
        self.assertIn("Unknown", agent.handle_console_command(self.handler.state, "hello"))
        self.assertIn("type n", agent.handle_console_command(self.handler.state, "help").lower())
        self.assertEqual(self.handler.state.pair_code, before)

    def test_console_loop_reads_until_closed(self):
        out = io.StringIO()
        agent.console_loop(self.handler.state, io.StringIO("n\nhelp\n"), out)
        self.assertIn(self.handler.state.pair_code, out.getvalue())
        self.assertIn("Ctrl+C", out.getvalue())


class NoTerminalHintTests(unittest.TestCase):
    """Started without a terminal (a service, a shortcut, input redirected), "type n" can't work."""

    def setUp(self):
        self.handler = HandlerHarness()
        self.handler.server.agent_state.interactive = False

    def test_expired_code_says_restart(self):
        self.handler.state.code_expires_at = time.monotonic() - 1
        agent.Handler._pair(self.handler, {"code": "01234567"})
        status, data = self.handler.responses[-1]
        self.assertEqual(status, 410)
        self.assertIn("Restart the agent for a new code.", data["message"])
        self.assertNotIn("type n", data["message"])

    def test_already_paired_says_restart(self):
        agent.Handler._pair(self.handler, {"code": "01234567"})
        agent.Handler._pair(self.handler, {"code": "01234567"})
        status, data = self.handler.responses[-1]
        self.assertEqual(status, 409)
        self.assertIn("Restart the agent", data["message"])
        self.assertNotIn("type n", data["message"])

    def test_hint_follows_the_terminal(self):
        self.assertIn("type n", agent.new_code_hint(True))
        self.assertEqual(agent.new_code_hint(False), "Restart the agent for a new code.")
        self.assertTrue(agent.AgentState().interactive)

    def test_main_without_terminal_prints_restart_hint(self):
        fake_server = SimpleNamespace(serve_forever=lambda: (_ for _ in ()).throw(KeyboardInterrupt()), server_close=lambda: None)
        out = io.StringIO()
        with patch.object(agent, "start_server", return_value=fake_server), patch.object(agent.sys, "stdin", io.StringIO("")), \
                patch.object(agent.sys, "stdout", out), patch.object(agent.threading, "Thread") as thread:
            agent.main()
        self.assertIn("restart the agent for a new code", out.getvalue())
        self.assertNotIn("Type n", out.getvalue())
        thread.assert_not_called()


class PortInUseTests(unittest.TestCase):
    def test_second_copy_exits_with_a_clear_message(self):
        taken = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        try:
            taken.bind(("127.0.0.1", 0))
            taken.listen(1)
            port = taken.getsockname()[1]
            err, out = io.StringIO(), io.StringIO()
            with patch.object(agent, "PORT", port), patch.object(agent.sys, "stderr", err), patch.object(agent.sys, "stdout", out):
                with self.assertRaises(SystemExit) as stop:
                    agent.main()
        finally:
            taken.close()
        self.assertNotEqual(stop.exception.code, 0)
        self.assertIn(f"KALKI desktop agent is already running on port {port} (or the port is in use)", err.getvalue())
        self.assertNotIn("Traceback", err.getvalue())
        self.assertNotIn("listening", out.getvalue())

    def test_second_agent_cannot_share_the_port(self):
        # Never SO_REUSEPORT: with it, two copies of the agent could both listen on the same port.
        first = agent.start_server(agent.AgentState(), port=0)
        try:
            self.assertFalse(first.allow_reuse_port)
            with self.assertRaises(OSError):
                agent.start_server(agent.AgentState(), port=first.server_address[1]).server_close()
        finally:
            first.server_close()

    def test_any_bind_error_is_reported_not_raised(self):
        err = io.StringIO()
        with patch.object(agent, "ThreadingHTTPServer", side_effect=OSError(98, "Address already in use")), \
                patch.object(agent.sys, "stderr", err), patch("builtins.print", wraps=print):
            with self.assertRaises(SystemExit) as stop:
                agent.main()
        self.assertEqual(stop.exception.code, 1)
        self.assertIn(f"already running on port {agent.PORT}", err.getvalue())
        self.assertIn("Address already in use", err.getvalue())


if __name__ == "__main__":
    unittest.main()
