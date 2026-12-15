import express from "express";

export function createAuthRouter({ authService }) {
  const router = express.Router();

  router.post("/login", (req, res) => {
    const token = authService.login(req.body?.email, req.body?.password);
    if (!token) {
      return res.status(401).json({ error: "Invalid admin credentials" });
    }

    res.json({ token, expiresIn: 86400 });
  });

  return router;
}
