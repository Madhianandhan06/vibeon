import mongoose from "mongoose";

const songSchema = new mongoose.Schema(
  {
    title: {
      type: String,
      required: true,
      trim: true,
      maxlength: 200
    },
    artist: {
      type: String,
      required: true,
      trim: true,
      maxlength: 200
    },
    album: {
      type: String,
      required: true,
      trim: true,
      maxlength: 200
    },
    duration: {
      type: Number,
      required: true,
      min: 0
    },
    coverImageUrl: {
      type: String,
      required: true,
      trim: true
    },
    audioUrl: {
      type: String,
      required: true,
      trim: true
    },
    genre: {
      type: String,
      required: true,
      trim: true,
      maxlength: 100
    }
  },
  {
    timestamps: true,
    versionKey: false
  }
);

songSchema.index({ title: 1, artist: 1 });
songSchema.index({ title: "text", artist: "text", album: "text" });

export const Song = mongoose.model("Song", songSchema);
