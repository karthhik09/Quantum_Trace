# Multi-stage Dockerfile for running QuantumTrace Go chaincode as CCaaS.
FROM golang:1.22-alpine AS builder
WORKDIR /src

COPY go.mod go.sum ./
RUN go mod download

COPY *.go ./
RUN CGO_ENABLED=0 GOOS=linux go build -o /out/chaincode .

FROM alpine:3.20
WORKDIR /app
COPY --from=builder /out/chaincode /app/chaincode

ENV CHAINCODE_SERVER_ADDRESS=0.0.0.0:9999
EXPOSE 9999

CMD ["/app/chaincode"]

