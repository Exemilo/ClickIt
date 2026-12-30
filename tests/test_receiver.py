import socket
import threading
import unittest

from usb_receiver import address, serve


class FakeOutput:
    def __init__(self):
        self.mouse_frames = []
        self.game_frames = []
        self.neutral_calls = 0

    def mouse(self, payload):
        self.mouse_frames.append(payload)

    def game(self, payload):
        self.game_frames.append(payload)

    def neutral(self):
        self.neutral_calls += 1


class ReceiverTests(unittest.TestCase):
    def test_address_ipv4(self):
        self.assertEqual(address("192.168.1.5:43927"), "192.168.1.5:43927")

    def test_address_ipv6(self):
        self.assertEqual(address("[2001:db8::1]:43927"), "[2001:db8::1]:43927")

    def test_address_rejects_bad_port_and_host(self):
        for value in ("192.168.1.5", "192.168.1.5:0",
                      "192.168.1.5:70000", "not-an-ip:1234"):
            with self.subTest(value=value):
                with self.assertRaises(ValueError):
                    address(value)

    def test_authenticated_protocol_frames(self):
        server, client = socket.socketpair()
        server.settimeout(3)
        client.settimeout(3)
        output = FakeOutput()
        token = "a" * 48
        worker = threading.Thread(target=serve, args=(server, token, output))
        worker.start()
        client.sendall((token + "\n").encode("ascii"))
        self.assertEqual(client.recv(1), b"\x06")
        client.sendall(b"\x01" + bytes([1, 2, 3, 4, 5]))
        self.assertEqual(client.recv(1), b"\x06")
        client.sendall(b"\x02" + bytes(range(8)))
        self.assertEqual(client.recv(1), b"\x06")
        client.close()
        worker.join(timeout=3)
        server.close()
        self.assertFalse(worker.is_alive())
        self.assertEqual(output.mouse_frames, [bytes([1, 2, 3, 4, 5])])
        self.assertEqual(output.game_frames, [bytes(range(8))])
        self.assertEqual(output.neutral_calls, 1)

    def test_wrong_token_is_rejected(self):
        server, client = socket.socketpair()
        server.settimeout(3)
        client.settimeout(3)
        output = FakeOutput()
        worker = threading.Thread(target=serve, args=(server, "b" * 48, output))
        worker.start()
        client.sendall(("a" * 48 + "\n").encode("ascii"))
        client.shutdown(socket.SHUT_WR)
        worker.join(timeout=3)
        client.close()
        server.close()
        self.assertFalse(worker.is_alive())
        self.assertEqual(output.mouse_frames, [])
        self.assertEqual(output.neutral_calls, 0)


if __name__ == "__main__":
    unittest.main()
