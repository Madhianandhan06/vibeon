export function notFoundHandler(req, res) {
  res.status(404).json({
    error: "Not found",
    path: req.originalUrl
  });
}

export function errorHandler(error, req, res, next) {
  if (res.headersSent) {
    return next(error);
  }

  const status =
    error.name === "MulterError" ||
    error.name === "ValidationError" ||
    error.name === "CastError"
      ? 400
      : error.status ?? error.statusCode ?? 500;
  const publicMessage =
    status >= 500 ? "Internal server error" : error.message;

  if (status >= 500) {
    console.error(error);
  }

  res.status(status).json({
    error: publicMessage
  });
}
