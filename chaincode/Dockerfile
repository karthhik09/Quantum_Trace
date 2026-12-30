# Multi-stage Dockerfile for running QuantumTrace Go chaincode as CCaaS.
FROM golang:1.22-alpine AS builder
WORKDIR /src

COPY go.mod go.sum ./
RUN go mod download

COPY *.go ./
RUN CGO_ENABLED=0 GOOS=linux go build -o /out/chaincode .

FROM alpine:3.20
ARG CC_SERVER_PORT=9999
RUN adduser -D -H chaincode
WORKDIR /app
COPY --from=builder /out/chaincode /app/chaincode

USER chaincode
ENV CHAINCODE_SERVER_ADDRESS=0.0.0.0:${CC_SERVER_PORT}
EXPOSE ${CC_SERVER_PORT}

CMD ["/app/chaincode"]
